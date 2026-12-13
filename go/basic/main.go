// Command favorites is a BotRunner sample bot. It asks the caller's name, lets a language model
// find out their favorite color and animal, reads all three back, and hangs up.
package main

import (
	"context"
	"fmt"
	"log"
	"net/http"
	"os"

	botrunner "code.veloquix.com/veloquix/botrunner-sdk/go"
)

const maxAttempts = 3

func main() {
	bot, err := botrunner.New(botrunner.Options{
		AccountID:     os.Getenv("BOTRUNNER_ACCOUNT_ID"),
		ApplicationID: os.Getenv("BOTRUNNER_APPLICATION_ID"),
	})
	if err != nil {
		log.Fatal(err)
	}

	port := os.Getenv("PORT")
	if port == "" {
		port = "8080"
	}

	http.Handle("/botrunner", bot.Handler(botrunner.HandlerFunc(favorites)))
	log.Printf("Listening on :%s", port)
	log.Fatal(http.ListenAndServe(":"+port, nil))
}

// favorites decides what happens next each time BotRunner reports an event.
func favorites(ctx context.Context, c *botrunner.Conversation) error {
	switch event := c.Event.(type) {
	case *botrunner.CallReceived:
		c.Say("greeting", "Hello, and thanks for calling.")
		askName(c, "What's your name?")

	case *botrunner.StringAnswerReceived:
		if event.QuestionName == "ask-name" {
			c.Variables.Set("name", event.Value)
			askFavorites(c, event.Value)
		}

	case *botrunner.InvalidAnswerReceived:
		if event.QuestionName == "ask-name" {
			c.SetFailures(c.Failures() + 1)
			if c.Failures() < maxAttempts {
				askName(c, "Sorry, I didn't catch that. What's your name?")
			} else {
				goodbye(c, "I'm having trouble hearing you.")
			}
		}

	case *botrunner.LLMComplete:
		if event.Outcome == nil || event.Outcome.IsFailure() {
			goodbye(c, "Sorry, I couldn't work out your favorites this time.")
			break
		}
		goodbye(c, fmt.Sprintf("So, %s, your favorite color is %s and your favorite animal is the %s.",
			c.Variables.Value("name"), event.Outcome.Values["color"], event.Outcome.Values["animal"]))
	}
	return nil
}

func askName(c *botrunner.Conversation, question string) {
	c.Ask("ask-name", question).AcceptText(botrunner.StringInput{})
}

// askFavorites hands the call to a language model until it knows both favorites.
func askFavorites(c *botrunner.Conversation, name string) {
	c.Add(&botrunner.LLMChat{
		Name: "favorites",
		Prompt: &botrunner.Prompt{
			Topic: "Find out the caller's favorite color and their favorite animal.",
			Role:  "A friendly host. The caller's name is " + name + "; use it. Ask for one thing at a time and keep it brief.",
			Tools: []botrunner.Tool{&botrunner.RequestInput{}},
			Outcomes: []botrunner.ExpectedOutcome{
				botrunner.ValuesOutcome("FAVORITES", "Favorites",
					"The caller has named both a favorite color and a favorite animal.",
					botrunner.Field{Name: "color", Description: "The caller's favorite color, as one or two words"},
					botrunner.Field{Name: "animal", Description: "The caller's favorite animal, singular"}),
			},
		},
	})
}

func goodbye(c *botrunner.Conversation, message string) {
	c.Say("summary", message)
	c.Say("goodbye", "Thanks for calling. Goodbye!")
	c.End("hang-up")
}
