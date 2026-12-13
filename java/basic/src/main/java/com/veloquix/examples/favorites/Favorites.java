package com.veloquix.examples.favorites;

import com.sun.net.httpserver.HttpServer;
import com.veloquix.botrunner.BotRunner;
import com.veloquix.botrunner.Conversation;
import com.veloquix.botrunner.actions.ExpectedOutcome;
import com.veloquix.botrunner.actions.Field;
import com.veloquix.botrunner.actions.LlmChat;
import com.veloquix.botrunner.actions.Prompt;
import com.veloquix.botrunner.actions.RequestInput;
import com.veloquix.botrunner.events.CallReceived;
import com.veloquix.botrunner.events.InvalidAnswerReceived;
import com.veloquix.botrunner.events.LlmComplete;
import com.veloquix.botrunner.events.StringAnswerReceived;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

/**
 * A BotRunner sample bot. Asks the caller's name, lets a language model find out their favorite
 * color and animal, reads all three back, and hangs up.
 */
public final class Favorites {
    private static final int MAX_ATTEMPTS = 3;

    private Favorites() {
    }

    public static void main(String[] args) throws Exception {
        BotRunner bot = BotRunner.builder()
                .accountId(System.getenv("BOTRUNNER_ACCOUNT_ID"))
                .applicationId(System.getenv("BOTRUNNER_APPLICATION_ID"))
                .build();

        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/botrunner", bot.httpHandler(Favorites::handle));
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        System.out.println("Listening on :" + port);
    }

    /** Decides what happens next each time BotRunner reports an event. */
    static void handle(Conversation conversation) {
        switch (conversation.event()) {
            case CallReceived call -> {
                conversation.say("greeting", "Hello, and thanks for calling.");
                askName(conversation, "What's your name?");
            }
            case StringAnswerReceived answer when "ask-name".equals(answer.questionName()) -> {
                conversation.variables().set("name", answer.value());
                askFavorites(conversation, answer.value());
            }
            case InvalidAnswerReceived invalid when "ask-name".equals(invalid.questionName()) -> {
                conversation.setFailures(conversation.failures() + 1);
                if (conversation.failures() < MAX_ATTEMPTS) {
                    askName(conversation, "Sorry, I didn't catch that. What's your name?");
                } else {
                    goodbye(conversation, "I'm having trouble hearing you.");
                }
            }
            case LlmComplete done when done.outcome() != null && !done.outcome().isFailure() -> {
                String name = conversation.variables().get("name");
                String color = done.outcome().values().get("color");
                String animal = done.outcome().values().get("animal");
                goodbye(conversation, "So, " + name + ", your favorite color is " + color
                        + " and your favorite animal is the " + animal + ".");
            }
            case LlmComplete failed ->
                goodbye(conversation, "Sorry, I couldn't work out your favorites this time.");
            default -> { }
        }
    }

    private static void askName(Conversation conversation, String question) {
        conversation.ask("ask-name", question).acceptText();
    }

    /** Hands the call to a language model until it knows both favorites. */
    private static void askFavorites(Conversation conversation, String name) {
        conversation.add(new LlmChat("favorites", new Prompt()
                .topic("Find out the caller's favorite color and their favorite animal.")
                .role("A friendly host. The caller's name is " + name
                        + "; use it. Ask for one thing at a time and keep it brief.")
                .tools(new RequestInput())
                .outcomes(ExpectedOutcome.values("FAVORITES", "Favorites",
                        "The caller has named both a favorite color and a favorite animal.",
                        new Field("color", "The caller's favorite color, as one or two words"),
                        new Field("animal", "The caller's favorite animal, singular")))));
    }

    private static void goodbye(Conversation conversation, String message) {
        conversation.say("summary", message);
        conversation.say("goodbye", "Thanks for calling. Goodbye!");
        conversation.end("hang-up");
    }
}
