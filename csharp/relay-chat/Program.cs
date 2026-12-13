using System;
using System.Collections.Generic;
using System.Threading;
using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Http;
using RelayChat;
using Veloquix.BotRunner;
using Veloquix.Chatbot.Relay;

var builder = WebApplication.CreateBuilder(args);

builder.Services.AddBotRunner<RelayChatBot>(options =>
{
    options.AccountId = Environment.GetEnvironmentVariable("BOTRUNNER_ACCOUNT_ID");
    options.ApplicationId = Environment.GetEnvironmentVariable("BOTRUNNER_APPLICATION_ID");
});

var channelId = Environment.GetEnvironmentVariable("VELOQUIX_CHANNEL_ID");

// One relay for the whole server: it keeps the application's token between requests.
var relay = new ChatRelay(new ChatRelayOptions
{
    Endpoint = Environment.GetEnvironmentVariable("VELOQUIX_ENDPOINT"),
    ChannelId = channelId,
    ClientId = Environment.GetEnvironmentVariable("VELOQUIX_CLIENT_ID"),
    ClientSecret = Environment.GetEnvironmentVariable("VELOQUIX_CLIENT_SECRET"),
});

var app = builder.Build();

// BotRunner calls this for every turn of the conversation.
app.MapBotRunner("/botrunner");

// The chat widget calls this, with the site's cookie, to start a chat or pick one back up. The server
// says who is signed in, and the relay opens the chat with Veloquix in that person's name.
app.MapPost("/chat/sessions", async (HttpContext http, SessionRequest asked, CancellationToken stop) =>
{
    var person = Site.SignedIn(http);
    if (person == null) return Results.Unauthorized();

    // The answer is the key to this person's chat, so nothing should keep a copy of it.
    http.Response.Headers.CacheControl = "no-store";
    var answer = await relay.OpenSessionAsync(asked.InstanceId, new ChatUser
    {
        Id = person.Id,
        Name = person.Name,
        Email = person.Email,
        Attributes = new Dictionary<string, string> { ["plan"] = person.Plan },
    }, stop);
    return Results.Content(answer.Body, answer.ContentType, statusCode: answer.Status);
});

// The rest is the stand-in website.
app.MapGet("/", (HttpContext http) => Results.Content(Site.Page(Site.SignedIn(http), channelId), "text/html; charset=utf-8"));

app.MapPost("/sign-in", async (HttpContext http) =>
{
    var form = await http.Request.ReadFormAsync();
    Site.SignIn(http, form["person"]);
    return Results.Redirect("/");
});

app.MapPost("/sign-out", (HttpContext http) =>
{
    Site.SignOut(http);
    return Results.Redirect("/");
});

app.Run();

record SessionRequest(string InstanceId);
