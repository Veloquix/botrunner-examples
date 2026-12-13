package com.veloquix.examples.relaychat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import com.veloquix.botrunner.BotRunner;
import com.veloquix.botrunner.Conversation;
import com.veloquix.botrunner.Sender;
import com.veloquix.botrunner.actions.Choice;
import com.veloquix.botrunner.events.InvalidAnswerReceived;
import com.veloquix.botrunner.events.MessageReceived;
import com.veloquix.botrunner.events.StringAnswerReceived;
import com.veloquix.chatbot.relay.ChatRelay;
import com.veloquix.chatbot.relay.ChatRelayException;
import com.veloquix.chatbot.relay.ChatUser;
import com.veloquix.chatbot.relay.RelayAnswer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * A BotRunner sample bot for a relayed web chat. Answers questions about the account of whoever is
 * chatting. It never asks who that is: the site vouched for the person when it opened the chat, and
 * they arrive as {@code conversation.sender()}.
 */
public final class RelayChat {
    private static final String CHANNEL_ID = System.getenv("VELOQUIX_CHANNEL_ID");
    private static final ObjectMapper JSON = new ObjectMapper();

    private RelayChat() {
    }

    public static void main(String[] args) throws Exception {
        BotRunner bot = BotRunner.builder()
                .accountId(System.getenv("BOTRUNNER_ACCOUNT_ID"))
                .applicationId(System.getenv("BOTRUNNER_APPLICATION_ID"))
                .build();

        // One relay for the whole server: it keeps the application's token between requests.
        ChatRelay relay = ChatRelay.builder()
                .endpoint(System.getenv("VELOQUIX_ENDPOINT"))
                .channelId(CHANNEL_ID)
                .clientId(System.getenv("VELOQUIX_CLIENT_ID"))
                .clientSecret(System.getenv("VELOQUIX_CLIENT_SECRET"))
                .build();

        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        // BotRunner calls this for every turn of the conversation.
        server.createContext("/botrunner", bot.httpHandler(RelayChat::handle));

        // The chat widget calls this, with the site's cookie, to start a chat or pick one back up. The
        // server says who is signed in, and the relay opens the chat with Veloquix in that person's name.
        server.createContext("/chat/sessions", post(exchange -> {
            Person person = signedIn(exchange);
            if (person == null) {
                respond(exchange, 401, "text/plain", "Sign in first.");
                return;
            }
            String instanceId = JSON.readTree(exchange.getRequestBody()).path("instanceId").asText(null);
            try {
                RelayAnswer answer = relay.openSession(instanceId, ChatUser.of(person.id())
                        .name(person.name())
                        .email(person.email())
                        .attribute("plan", person.plan()));
                // The answer is the key to this person's chat, so nothing should keep a copy of it.
                exchange.getResponseHeaders().set("Cache-Control", "no-store");
                respond(exchange, answer.status(), answer.contentType(), answer.body());
            } catch (ChatRelayException e) {
                System.err.println(e.getMessage());
                respond(exchange, 502, "text/plain", "Chat is unavailable.");
            }
        }));

        // The rest is the stand-in website.
        server.createContext("/sign-in", post(exchange -> {
            String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String id = form.startsWith("person=") ? URLDecoder.decode(form.substring(7), StandardCharsets.UTF_8) : "";
            for (Person person : PEOPLE) {
                if (person.id().equals(id)) {
                    byte[] token = new byte[32];
                    RANDOM.nextBytes(token);
                    String session = HexFormat.of().formatHex(token);
                    SESSIONS.put(session, person);
                    // SameSite keeps other sites from posting to /chat/sessions with this cookie.
                    exchange.getResponseHeaders().add("Set-Cookie", "session=" + session + "; Path=/; HttpOnly; SameSite=Lax");
                }
            }
            redirectHome(exchange);
        }));

        server.createContext("/sign-out", post(exchange -> {
            String session = sessionOf(exchange);
            if (session != null) {
                SESSIONS.remove(session);
            }
            exchange.getResponseHeaders().add("Set-Cookie", "session=; Path=/; Max-Age=0");
            redirectHome(exchange);
        }));

        server.createContext("/", exchange -> {
            if ("/".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, "text/html; charset=utf-8", page(signedIn(exchange)));
            } else {
                respond(exchange, 404, "text/plain", "Not found.");
            }
        });

        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        System.out.println("Listening on :" + port);
    }

    /** Decides what happens next each time BotRunner reports an event. */
    static void handle(Conversation conversation) {
        Sender person = conversation.sender();

        switch (conversation.event()) {
            // The first thing the person writes opens the conversation.
            case MessageReceived message when !person.isVerified() -> {
                conversation.say("signed-out", "This chat is for people who are signed in to the site.");
                conversation.end("close");
            }
            case MessageReceived message -> {
                conversation.say("hello", "Hi " + person.name() + ". You're signed in, so I already know who you are.");
                askWhatNext(conversation, "What would you like to know?");
            }
            case StringAnswerReceived answer when isMenu(answer, "plan") -> {
                conversation.say("plan", "You're on the " + person.attribute("plan") + " plan.");
                askWhatNext(conversation, "Anything else?");
            }
            case StringAnswerReceived answer when isMenu(answer, "email") -> {
                conversation.say("email", "We have " + person.email() + " on file for you.");
                askWhatNext(conversation, "Anything else?");
            }
            case StringAnswerReceived answer when "menu".equals(answer.questionName()) -> {
                conversation.say("goodbye", "Goodbye, " + person.name() + ".");
                conversation.end("close");
            }
            case InvalidAnswerReceived invalid when "menu".equals(invalid.questionName()) ->
                askWhatNext(conversation, "Sorry, I can only help with these.");
            default -> { }
        }
    }

    private static boolean isMenu(StringAnswerReceived answer, String choice) {
        return "menu".equals(answer.questionName()) && choice.equals(answer.value());
    }

    /** Shows the three things this bot can do as buttons in the chat. */
    private static void askWhatNext(Conversation conversation, String question) {
        conversation.ask("menu", question).showChoices(
                new Choice("plan", "Which plan am I on?"),
                new Choice("email", "Which email do you have for me?"),
                new Choice("done", "That's all"));
    }

    // A stand-in for your website: two people, a sign-in that asks for no password, and one page. Yours
    // already has all three. What matters is that the server knows who is signed in.

    record Person(String id, String name, String email, String plan) {
    }

    private static final List<Person> PEOPLE = List.of(
            new Person("u-1042", "Ada Lovelace", "ada@example.com", "Pro"),
            new Person("u-2077", "Grace Hopper", "grace@example.com", "Starter"));

    private static final Map<String, Person> SESSIONS = new ConcurrentHashMap<>();
    private static final SecureRandom RANDOM = new SecureRandom();

    private static String sessionOf(HttpExchange exchange) {
        String cookies = exchange.getRequestHeaders().getFirst("Cookie");
        if (cookies == null) {
            return null;
        }
        for (String cookie : cookies.split(";\\s*")) {
            if (cookie.startsWith("session=")) {
                return cookie.substring("session=".length());
            }
        }
        return null;
    }

    /** Whoever the request's session cookie belongs to, or null. */
    private static Person signedIn(HttpExchange exchange) {
        String session = sessionOf(exchange);
        return session == null ? null : SESSIONS.get(session);
    }

    /** The one page. Signed in, it carries the chat; its session route is this server's own. */
    private static String page(Person person) {
        String head = """
                <!doctype html>
                <meta charset="utf-8">
                <title>Relay chat example</title>
                <h1>Relay chat example</h1>
                """;
        if (person == null) {
            StringBuilder buttons = new StringBuilder();
            for (Person each : PEOPLE) {
                buttons.append("  <button name=\"person\" value=\"").append(html(each.id())).append("\">")
                        .append(html(each.name())).append("</button>\n");
            }
            return head
                    + "<p>Sign in as one of this site's two people. The chat appears once you have.</p>\n"
                    + "<form method=\"post\" action=\"/sign-in\">\n" + buttons + "</form>\n";
        }
        return head + """
                <p>Signed in as %s.</p>
                <form method="post" action="/sign-out"><button>Sign out</button></form>
                <script src="https://cdn.veloquix.com/libraries/chatbot/latest/chatbot.js" async
                        data-channel-id="%s"
                        data-session-url="/chat/sessions"
                        data-title="Relay chat example"
                        data-greeting="Say hello to start."></script>
                """.formatted(html(person.name()), html(CHANNEL_ID));
    }

    private static String html(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** Lets only a POST through to the handler. */
    private static HttpHandler post(HttpHandler handler) {
        return exchange -> {
            if ("POST".equals(exchange.getRequestMethod())) {
                handler.handle(exchange);
            } else {
                respond(exchange, 405, "text/plain", "POST only.");
            }
        };
    }

    private static void redirectHome(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Location", "/");
        exchange.sendResponseHeaders(303, -1);
        exchange.close();
    }

    private static void respond(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
