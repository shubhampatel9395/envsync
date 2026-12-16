# EnvSync in Spring Tool Suite

The EnvSyncDemo Java project uses sample data. Select any screenshot to inspect the original at full size.

## Switch profiles

Choose **dev** on the toolbar. You can switch to **qa** or **prod** without changing the base file.

[![Toolbar menu with dev selected and the project environment files visible](01-profile-selector.png)](01-profile-selector.png)

## Trace a value

The base file defines `API_URL` using `API_HOST`. With **dev** selected, `.env.dev` supplies the host and `.env.local` changes the log level to `DEBUG`. The manager shows both the effective and overridden definitions.

[![Environment Manager shows dev.example.com overriding api.example.com and the resulting URL](02-environment-manager.png)](02-environment-manager.png)

## Open project actions

Right-click the project and choose **EnvSync** to open the manager, create or open a file, change profiles or reload saved files.

[![Project context menu with the five EnvSync actions expanded](03-project-menu.png)](03-project-menu.png)

## Review project settings

Open **Properties → EnvSync** to see which file supplies each value. Review pending changes before using **Sync to .env**.

[![Project properties show APP_NAME from .env, API_HOST from .env.dev and LOG_LEVEL from .env.local](04-project-properties.png)](04-project-properties.png)

## Preview a Java launch

With **Follow Project Profile** selected, Atlas Demo uses the project's active dev profile. The preview shows which file defines each value and marks the generated profile as **Computed**.

[![Atlas Demo uses the EnvSync Java Launcher with API_HOST from .env.dev and LOG_LEVEL from .env.local](05-launch-configuration.png)](05-launch-configuration.png)

## Check the running application

The base file defines `API_URL` using `API_HOST`. The dev profile supplies `dev.example.com`, and the local override changes the log level from `INFO` to `DEBUG`.

[![Atlas Demo console shows the dev profile, https://dev.example.com/v1 and DEBUG beside the base .env file](06-runtime-output.png)](06-runtime-output.png)

See [Configuration](../configuration.md) for launch settings and precedence.
