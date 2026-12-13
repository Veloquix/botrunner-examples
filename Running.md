# Running the BotRunner examples

Set `BOTRUNNER_ACCOUNT_ID` and `BOTRUNNER_APPLICATION_ID` before starting either example. Set the app's webhook to the HTTPS address of its `/botrunner` route. The examples use port 8080 with the commands below. For C# use `ASPNETCORE_URLS` to change it, and for the other languages use `PORT`.

## Run from source

Choose `basic` for Favorites or `relay-chat` for signed-in chat. Run the commands from that subdirectory of the language you want to use.

### C# (.NET 10)

Add the Veloquix NuGet source once.

```sh
dotnet nuget add source https://code.veloquix.com/api/packages/Veloquix/nuget/index.json --name veloquix
ASPNETCORE_URLS=http://+:8080 dotnet run
```

### TypeScript (Node.js 20+)

```sh
npm install
npm run build
npm start
```

### Python (3.11+)

```sh
python3 -m venv .venv
.venv/bin/pip install -r requirements.txt
.venv/bin/python favorites.py
```

For Relay chat, run `.venv/bin/python relay_chat.py` as the last command.

### Go (1.23+)

```sh
export GOPROXY=https://code.veloquix.com/api/packages/Veloquix/go,https://proxy.golang.org,direct
export GONOSUMDB=code.veloquix.com
go get code.veloquix.com/veloquix/botrunner-sdk/go@latest
go run .
```

For Relay chat, also run `go get code.veloquix.com/veloquix/chatbot/packages/relay/go@latest` before `go run .`.

### Java (JDK 21 and Maven)

```sh
mvn compile exec:java
```

## Relay settings

Set these additional variables on the server.

| Variable | Value |
| --- | --- |
| `VELOQUIX_CHANNEL_ID` | Your Relay chat channel ID |
| `VELOQUIX_ENDPOINT` | Your Veloquix chat endpoint, for example `https://omni-ingress.live.veloquix.com` |
| `VELOQUIX_CLIENT_ID` | Your BotRunner application's client ID |
| `VELOQUIX_CLIENT_SECRET` | Your BotRunner application's client secret |

In the portal, select the Relay channel in your application's Channels list to see its channel ID and endpoint. The client ID and secret are shown when the application is created, and the application's Client secret card issues a new secret.

Open the running site's home page, for example `http://localhost:8080/`, and choose Ada Lovelace or Grace Hopper. The demo uses sample users and a passwordless demo sign-in. The browser needs network access to the Veloquix WebSocket. BotRunner needs access to your HTTPS webhook.

## Run the prebuilt Favorites bot

Download and extract the `favorites-csharp-*` archive for your preferred release. With the ASP.NET Core 10 runtime installed and both BotRunner IDs set, run this from the extracted folder.

```sh
ASPNETCORE_URLS=http://+:8080 dotnet Favorites.dll
```

See [release downloads](https://code.veloquix.com/Veloquix/botrunner-examples/releases) and [how to verify an archive](https://code.veloquix.com/Veloquix/botrunner-sdk#verifying-a-download).
