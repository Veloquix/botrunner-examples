The BotRunner examples, build {version}: the Favorites and Relay chat sample bots in C#, TypeScript, Python, Go and Java. All of them compiled against the newest [BotRunner SDK](https://code.veloquix.com/Veloquix/botrunner-sdk) when this release was cut.

The examples are source to read and copy, and the source archives below hold all of them. The C# Favorites bot is also attached already built, as a starter bot that runs without a toolchain:

| File | What it is |
|---|---|
| `favorites-csharp-{version}.tar.gz`, or the same thing as a `.zip` | The C# bot, published for .NET 10 with BotRunner SDK {sdk}. It needs the ASP.NET Core 10 runtime and nothing else. |

Unpack it into a folder of its own and start it with the settings [Running.md](https://code.veloquix.com/Veloquix/botrunner-examples/src/branch/trunk/Running.md) describes:

```sh
mkdir favorites && tar -xzf favorites-csharp-{version}.tar.gz -C favorites && cd favorites
BOTRUNNER_ACCOUNT_ID=… BOTRUNNER_APPLICATION_ID=… ASPNETCORE_URLS=http://+:8080 dotnet Favorites.dll
```

The `VERSION` file inside names the build, the commit it came from and the SDK it carries.

Each archive has a detached GPG signature beside it (`.asc`), and `SHA256SUMS` lists them both. To check what you downloaded, import the [Veloquix release key](https://code.veloquix.com/Veloquix/keys), then run these in the folder with the files:

```sh
gpg --verify SHA256SUMS.asc SHA256SUMS
sha256sum --check --ignore-missing SHA256SUMS
```
