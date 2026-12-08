using System;
using Favorites;
using Microsoft.AspNetCore.Builder;
using Veloquix.BotRunner;

var builder = WebApplication.CreateBuilder(args);

builder.Services.AddBotRunner<FavoritesBot>(options =>
{
    options.AccountId = Environment.GetEnvironmentVariable("BOTRUNNER_ACCOUNT_ID");
    options.ApplicationId = Environment.GetEnvironmentVariable("BOTRUNNER_APPLICATION_ID");
});

var app = builder.Build();
app.MapBotRunner("/botrunner");
app.Run();
