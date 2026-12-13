using System.Threading;
using System.Threading.Tasks;
using Veloquix.BotRunner;
using Veloquix.BotRunner.Actions;
using Veloquix.BotRunner.Events;

namespace RelayChat;

/// <summary>
/// Answers questions about the account of whoever is chatting. It never asks who that is: the site
/// vouched for the person when it opened the chat, and they arrive as <c>conversation.Sender</c>.
/// </summary>
public class RelayChatBot : IBotHandler
{
    public Task HandleAsync(Conversation conversation, CancellationToken cancellationToken)
    {
        var person = conversation.Sender;

        switch (conversation.Event)
        {
            // The first thing the person writes opens the conversation.
            case MessageReceived when !person.IsVerified:
                conversation.Say("signed-out", "This chat is for people who are signed in to the site.");
                conversation.End("close");
                break;

            case MessageReceived:
                conversation.Say("hello", $"Hi {person.Name}. You're signed in, so I already know who you are.");
                AskWhatNext(conversation, "What would you like to know?");
                break;

            case StringAnswerReceived { QuestionName: "menu", Value: "plan" }:
                conversation.Say("plan", $"You're on the {person.Attribute("plan")} plan.");
                AskWhatNext(conversation, "Anything else?");
                break;

            case StringAnswerReceived { QuestionName: "menu", Value: "email" }:
                conversation.Say("email", $"We have {person.Email} on file for you.");
                AskWhatNext(conversation, "Anything else?");
                break;

            case StringAnswerReceived { QuestionName: "menu" }:
                conversation.Say("goodbye", $"Goodbye, {person.Name}.");
                conversation.End("close");
                break;

            case InvalidAnswerReceived { QuestionName: "menu" }:
                AskWhatNext(conversation, "Sorry, I can only help with these.");
                break;
        }

        return Task.CompletedTask;
    }

    /// <summary>Shows the three things this bot can do as buttons in the chat.</summary>
    private static void AskWhatNext(Conversation conversation, string question)
        => conversation.Ask("menu", question).ShowChoices(
            new Choice("plan", "Which plan am I on?"),
            new Choice("email", "Which email do you have for me?"),
            new Choice("done", "That's all"));
}
