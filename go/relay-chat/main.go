// Command relay-chat is a BotRunner sample bot for a relayed web chat. It answers questions about
// the account of whoever is chatting. It never asks who that is: the site vouched for the person
// when it opened the chat, and they arrive as c.Sender.
package main

import (
	"context"
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"html/template"
	"log"
	"net/http"
	"os"
	"sync"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
	chatrelay "code.veloquix.com/veloquix/chatbot/packages/relay/go"
)

func main() {
	bot, err := botrunner.New(botrunner.Options{
		AccountID:     os.Getenv("BOTRUNNER_ACCOUNT_ID"),
		ApplicationID: os.Getenv("BOTRUNNER_APPLICATION_ID"),
	})
	if err != nil {
		log.Fatal(err)
	}

	channelID := os.Getenv("VELOQUIX_CHANNEL_ID")

	// One relay for the whole server: it keeps the application's token between requests.
	relay, err := chatrelay.New(chatrelay.Options{
		Endpoint:     os.Getenv("VELOQUIX_ENDPOINT"),
		ChannelID:    channelID,
		ClientID:     os.Getenv("VELOQUIX_CLIENT_ID"),
		ClientSecret: os.Getenv("VELOQUIX_CLIENT_SECRET"),
	})
	if err != nil {
		log.Fatal(err)
	}

	port := os.Getenv("PORT")
	if port == "" {
		port = "8080"
	}

	// BotRunner calls this for every turn of the conversation.
	http.Handle("/botrunner", bot.Handler(botrunner.HandlerFunc(relayChat)))

	// The chat widget calls this, with the site's cookie, to start a chat or pick one back up. The
	// server says who is signed in, and the relay opens the chat with Veloquix in that person's name.
	http.HandleFunc("POST /chat/sessions", func(w http.ResponseWriter, r *http.Request) {
		who := signedIn(r)
		if who == nil {
			http.Error(w, "sign in first", http.StatusUnauthorized)
			return
		}
		var asked struct {
			InstanceID string `json:"instanceId"`
		}
		_ = json.NewDecoder(r.Body).Decode(&asked)

		answer, err := relay.OpenSession(r.Context(), asked.InstanceID, chatrelay.User{
			ID:         who.ID,
			Name:       who.Name,
			Email:      who.Email,
			Attributes: map[string]string{"plan": who.Plan},
		})
		if err != nil {
			log.Print(err)
			http.Error(w, "chat is unavailable", http.StatusBadGateway)
			return
		}
		// The answer is the key to this person's chat, so nothing should keep a copy of it.
		w.Header().Set("Cache-Control", "no-store")
		answer.WriteTo(w)
	})

	// The rest is the stand-in website.
	http.HandleFunc("GET /{$}", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		if err := page.Execute(w, pageData{Person: signedIn(r), People: people, ChannelID: channelID}); err != nil {
			log.Print(err)
		}
	})

	http.HandleFunc("POST /sign-in", func(w http.ResponseWriter, r *http.Request) {
		for _, who := range people {
			if who.ID != r.FormValue("person") {
				continue
			}
			session, err := signIn(who)
			if err != nil {
				http.Error(w, "sign-in failed", http.StatusInternalServerError)
				return
			}
			// SameSite keeps other sites from posting to /chat/sessions with this cookie.
			http.SetCookie(w, &http.Cookie{Name: "session", Value: session, Path: "/", HttpOnly: true, SameSite: http.SameSiteLaxMode})
		}
		http.Redirect(w, r, "/", http.StatusSeeOther)
	})

	http.HandleFunc("POST /sign-out", func(w http.ResponseWriter, r *http.Request) {
		if cookie, err := r.Cookie("session"); err == nil {
			sessionsMu.Lock()
			delete(sessions, cookie.Value)
			sessionsMu.Unlock()
		}
		http.SetCookie(w, &http.Cookie{Name: "session", Path: "/", MaxAge: -1})
		http.Redirect(w, r, "/", http.StatusSeeOther)
	})

	log.Printf("Listening on :%s", port)
	log.Fatal(http.ListenAndServe(":"+port, nil))
}

// relayChat decides what happens next each time BotRunner reports an event.
func relayChat(ctx context.Context, c *botrunner.Conversation) error {
	who := c.Sender

	switch event := c.Event.(type) {
	// The first thing the person writes opens the conversation.
	case *botrunner.MessageReceived:
		if !who.IsVerified() {
			c.Say("signed-out", "This chat is for people who are signed in to the site.")
			c.End("close")
			break
		}
		c.Say("hello", "Hi "+who.Name()+". You're signed in, so I already know who you are.")
		askWhatNext(c, "What would you like to know?")

	case *botrunner.StringAnswerReceived:
		if event.QuestionName != "menu" {
			break
		}
		switch event.Value {
		case "plan":
			c.Say("plan", "You're on the "+who.Attribute("plan")+" plan.")
			askWhatNext(c, "Anything else?")
		case "email":
			c.Say("email", "We have "+who.Email()+" on file for you.")
			askWhatNext(c, "Anything else?")
		default:
			c.Say("goodbye", "Goodbye, "+who.Name()+".")
			c.End("close")
		}

	case *botrunner.InvalidAnswerReceived:
		if event.QuestionName == "menu" {
			askWhatNext(c, "Sorry, I can only help with these.")
		}
	}
	return nil
}

// askWhatNext shows the three things this bot can do as buttons in the chat.
func askWhatNext(c *botrunner.Conversation, question string) {
	c.Ask("menu", question).ShowChoices(
		botrunner.Choice{Value: "plan", Label: "Which plan am I on?"},
		botrunner.Choice{Value: "email", Label: "Which email do you have for me?"},
		botrunner.Choice{Value: "done", Label: "That's all"},
	)
}

// A stand-in for your website: two people, a sign-in that asks for no password, and one page. Yours
// already has all three. What matters is that the server knows who is signed in.

type person struct {
	ID, Name, Email, Plan string
}

var people = []person{
	{ID: "u-1042", Name: "Ada Lovelace", Email: "ada@example.com", Plan: "Pro"},
	{ID: "u-2077", Name: "Grace Hopper", Email: "grace@example.com", Plan: "Starter"},
}

var (
	sessions   = map[string]person{}
	sessionsMu sync.Mutex
)

// signedIn returns whoever the request's session cookie belongs to, or nil.
func signedIn(r *http.Request) *person {
	cookie, err := r.Cookie("session")
	if err != nil {
		return nil
	}
	sessionsMu.Lock()
	defer sessionsMu.Unlock()
	if who, ok := sessions[cookie.Value]; ok {
		return &who
	}
	return nil
}

func signIn(who person) (string, error) {
	token := make([]byte, 32)
	if _, err := rand.Read(token); err != nil {
		return "", err
	}
	session := hex.EncodeToString(token)
	sessionsMu.Lock()
	sessions[session] = who
	sessionsMu.Unlock()
	return session, nil
}

type pageData struct {
	Person    *person
	People    []person
	ChannelID string
}

// page is the one page. Signed in, it carries the chat; its session route is this server's own.
var page = template.Must(template.New("page").Parse(`<!doctype html>
<meta charset="utf-8">
<title>Relay chat example</title>
<h1>Relay chat example</h1>
{{if .Person}}<p>Signed in as {{.Person.Name}}.</p>
<form method="post" action="/sign-out"><button>Sign out</button></form>
<script src="https://cdn.veloquix.com/libraries/chatbot/latest/chatbot.js" async
        data-channel-id="{{.ChannelID}}"
        data-session-url="/chat/sessions"
        data-title="Relay chat example"
        data-greeting="Say hello to start."></script>
{{else}}<p>Sign in as one of this site's two people. The chat appears once you have.</p>
<form method="post" action="/sign-in">
{{range .People}}  <button name="person" value="{{.ID}}">{{.Name}}</button>
{{end}}</form>
{{end}}`))
