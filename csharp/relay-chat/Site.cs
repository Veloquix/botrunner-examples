using System;
using System.Collections.Concurrent;
using System.Linq;
using System.Net;
using System.Security.Cryptography;
using Microsoft.AspNetCore.Http;

namespace RelayChat;

public record Person(string Id, string Name, string Email, string Plan);

/// <summary>
/// A stand-in for your website: two people, a sign-in that asks for no password, and one page. Yours
/// already has all three. What matters is that the server knows who is signed in.
/// </summary>
public static class Site
{
    private const string SessionCookie = "session";

    public static readonly Person[] People =
    [
        new("u-1042", "Ada Lovelace", "ada@example.com", "Pro"),
        new("u-2077", "Grace Hopper", "grace@example.com", "Starter")
    ];

    private static readonly ConcurrentDictionary<string, Person> Sessions = new();

    /// <summary>Whoever the request's session cookie belongs to, or null.</summary>
    public static Person SignedIn(HttpContext http)
        => http.Request.Cookies.TryGetValue(SessionCookie, out var session) && Sessions.TryGetValue(session, out var person)
            ? person
            : null;

    public static void SignIn(HttpContext http, string personId)
    {
        var person = People.FirstOrDefault(p => p.Id == personId);
        if (person == null) return;

        var session = Convert.ToHexString(RandomNumberGenerator.GetBytes(32));
        Sessions[session] = person;
        // SameSite keeps other sites from posting to /chat/sessions with this cookie.
        http.Response.Cookies.Append(SessionCookie, session,
            new CookieOptions { HttpOnly = true, SameSite = SameSiteMode.Lax, Path = "/" });
    }

    public static void SignOut(HttpContext http)
    {
        if (http.Request.Cookies.TryGetValue(SessionCookie, out var session)) Sessions.TryRemove(session, out _);
        http.Response.Cookies.Delete(SessionCookie);
    }

    /// <summary>The one page. Signed in, it carries the chat; its session route is this server's own.</summary>
    public static string Page(Person person, string channelId)
    {
        const string head = "<!doctype html>\n<meta charset=\"utf-8\">\n<title>Relay chat example</title>\n<h1>Relay chat example</h1>\n";

        if (person == null)
        {
            var buttons = string.Concat(People.Select(p =>
                $"  <button name=\"person\" value=\"{Html(p.Id)}\">{Html(p.Name)}</button>\n"));
            return head
                + "<p>Sign in as one of this site's two people. The chat appears once you have.</p>\n"
                + "<form method=\"post\" action=\"/sign-in\">\n" + buttons + "</form>\n";
        }

        return head
            + $"<p>Signed in as {Html(person.Name)}.</p>\n"
            + "<form method=\"post\" action=\"/sign-out\"><button>Sign out</button></form>\n"
            + "<script src=\"https://cdn.veloquix.com/libraries/chatbot/latest/chatbot.js\" async\n"
            + $"        data-channel-id=\"{Html(channelId)}\"\n"
            + "        data-session-url=\"/chat/sessions\"\n"
            + "        data-title=\"Relay chat example\"\n"
            + "        data-greeting=\"Say hello to start.\"></script>\n";
    }

    private static string Html(string text) => WebUtility.HtmlEncode(text);
}
