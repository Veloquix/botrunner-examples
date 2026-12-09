# BotRunner examples

This repo contains example bots on how to handle incoming messages from BotRunner in your service. All of these repos utilize the public
[BotRunner SDK](https://code.veloquix.com/Veloquix/botrunner-sdk).

## Favorites

Behold, the Favorites bot! It will ask you silly questions about your favorite color and animal, demonstrating how to use the BotRunner SDK. We provide examples in a few different languages:


| Language   | Folder              | Web server            |
|------------|---------------------|-----------------------|
| C#         | [`csharp/`](csharp) | ASP.NET Core          |
| TypeScript | [`npm/`](npm)       | Express               |
| Python     | [`python/`](python) | FastAPI               |
| Go         | [`go/`](go)         | `net/http`            |
| Java       | [`java/`](java)     | the JDK's HTTP server |

If the caller cannot be understood three times, or the model cannot
get an answer, the bot apologizes and ends the call.

## Running one

Each bot reads the same settings from the environment and listens for BotRunner on
`POST /botrunner`:

| Variable                   | Meaning                                   |
|----------------------------|-------------------------------------------|
| `BOTRUNNER_ACCOUNT_ID`     | your Veloquix account id                  |
| `BOTRUNNER_APPLICATION_ID` | the bot's application id                  |
| `PORT`                     | the port to listen on (default `8080`)    |

Calls that do not come from BotRunner for that account and application are refused, so there is
nothing useful to send it by hand: expose the port over HTTPS, give Veloquix
`https://your-host/botrunner` as the bot's webhook, and call the bot's number.

```sh
# C#
cd csharp
dotnet nuget add source https://code.veloquix.com/api/packages/Veloquix/nuget/index.json --name veloquix   # once
ASPNETCORE_URLS=http://+:8080 dotnet run

# TypeScript
cd npm
npm install && npm run build && npm start

# Python
cd python
python -m venv .venv && .venv/bin/pip install -r requirements.txt
.venv/bin/python favorites.py

# Go
cd go
go env -w GOPROXY=https://code.veloquix.com/api/packages/Veloquix/go,https://proxy.golang.org,direct GONOSUMDB=code.veloquix.com   # once
go get code.veloquix.com/veloquix/botrunner-sdk/go@latest
go run .

# Java
cd java
mvn compile exec:java
```

## A built starter bot

Every trunk build in which all five examples compile is cut as a
[release](https://code.veloquix.com/Veloquix/botrunner-examples/releases). Each release carries the
C# bot already built, as `favorites-csharp-<version>.tar.gz` and as a `.zip`, for when you want a
bot answering before you have a toolchain. It needs the ASP.NET Core 10 runtime and nothing else:

```sh
mkdir favorites && tar -xzf favorites-csharp-<version>.tar.gz -C favorites && cd favorites
BOTRUNNER_ACCOUNT_ID=… BOTRUNNER_APPLICATION_ID=… ASPNETCORE_URLS=http://+:8080 dotnet Favorites.dll
```

The `VERSION` file inside names the build, the commit it came from and the SDK it carries. Both
archives are signed with the Veloquix release key; the SDK's README explains
[how to verify a download](https://code.veloquix.com/Veloquix/botrunner-sdk#verifying-a-download).

## License

[MIT](LICENSE)
