using System.Collections.Generic;
using System.Threading;
using System.Threading.Tasks;
using Veloquix.BotRunner;
using Veloquix.BotRunner.Actions;
using Veloquix.BotRunner.Events;

namespace Favorites;

/// <summary>
/// Asks the caller's name, lets a language model find out their favorite color and animal, reads all
/// three back, and hangs up.
/// </summary>
public class FavoritesBot : IBotHandler
{
    private const int MaxAttempts = 3;

    public Task HandleAsync(Conversation conversation, CancellationToken cancellationToken)
    {
        switch (conversation.Event)
        {
            case CallReceived:
                conversation.Say("greeting", "Hello, and thanks for calling.");
                AskName(conversation, "What's your name?");
                break;

            case StringAnswerReceived answer when answer.QuestionName == "ask-name":
                conversation.Variables["name"] = answer.Value;
                AskFavorites(conversation, answer.Value);
                break;

            case InvalidAnswerReceived invalid when invalid.QuestionName == "ask-name":
                conversation.Failures++;
                if (conversation.Failures < MaxAttempts)
                {
                    AskName(conversation, "Sorry, I didn't catch that. What's your name?");
                }
                else
                {
                    Goodbye(conversation, "I'm having trouble hearing you.");
                }

                break;

            case LlmComplete { Outcome.IsFailure: false } done:
                var name = conversation.Variables["name"];
                var color = done.Outcome.Values.GetValueOrDefault("color");
                var animal = done.Outcome.Values.GetValueOrDefault("animal");
                Goodbye(conversation, $"So, {name}, your favorite color is {color} and your favorite animal is the {animal}.");
                break;

            case LlmComplete:
                Goodbye(conversation, "Sorry, I couldn't work out your favorites this time.");
                break;
        }

        return Task.CompletedTask;
    }

    private static void AskName(Conversation conversation, string question)
        => conversation.Ask("ask-name", question).AcceptText();

    /// <summary>Hands the call to a language model until it knows both favorites.</summary>
    private static void AskFavorites(Conversation conversation, string name)
        => conversation.Add(new LlmChat
        {
            Name = "favorites",
            Prompt = new Prompt
            {
                Topic = "Find out the caller's favorite color and their favorite animal.",
                Role = $"A friendly host. The caller's name is {name}; use it. Ask for one thing at a time and keep it brief.",
                Tools = [new RequestInput()],
                Outcomes =
                [
                    ExpectedOutcome.Values("FAVORITES", "Favorites", "The caller has named both a favorite color and a favorite animal.",
                        new Field("color", "The caller's favorite color, as one or two words"),
                        new Field("animal", "The caller's favorite animal, singular"))
                ]
            }
        });

    private static void Goodbye(Conversation conversation, string message)
    {
        conversation.Say("summary", message);
        conversation.Say("goodbye", "Thanks for calling. Goodbye!");
        conversation.End("hang-up");
    }
}
