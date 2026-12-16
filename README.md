<p align="center">

<a href="https://github.com/0x1e-dev/tach-extension-reignited/actions/workflows/build_push.yml">
<img alt="Build Status" src="https://img.shields.io/github/actions/workflow/status/0x1e-dev/tach-extension-reignited/build_push.yml?label=Build&style=for-the-badge"></a>

<img alt="Current Version" src="https://img.shields.io/endpoint?url=https://raw.githubusercontent.com/0x1e-dev/tach-extension-reignited/refs/heads/repo/badge-version.json&style=for-the-badge&color=61affe&label=Current%20Version">

<a href="https://intradeus.github.io/http-protocol-redirector/?r=tachiyomi://add-repo?url=https://raw.githubusercontent.com/0x1e-dev/tach-extension-reignited/repo/index.min.json">
    <img alt="Install Kavita Repo" src="https://img.shields.io/badge/Add%20Kavita%20Repo-49CC90?style=for-the-badge&labelColor=555555&color=49CC90&logo=android&logoColor=white">
</a>
</p>

# Kavita Extension

This repository contains the Kavita extension, compatible with [Komikku](https://github.com/komikku-app/komikku), [Mihon](https://github.com/mihonapp/mihon), Tachiyomi, and other forks.

> **Known issue:** with Mihon, volumes of a Kavita series can be marked as read by mistake. See [Volume sync problem and status](docs/volume-sync.md).

## Recommended & Tested

### - [Mihon](https://github.com/mihonapp/mihon)

### - [Komikku](https://github.com/komikku-app/komikku)

## Tested apps

Checked on a tablet against a real Kavita server with extension 1.6.34
(library 1.6). A dash means that step was not exercised in that app.

| App | Version | Browse and covers | Details and chapters | Reader |
|---|---|---|---|---|
| [Mihon](https://github.com/mihonapp/mihon) | 0.21.3 | ✅ | – | – |
| [Mihon](https://github.com/mihonapp/mihon) preview | 0.21.3-8334 | ✅ | ✅ | ✅ |
| [Komikku](https://github.com/komikku-app/komikku) | 1.14.2 | ✅ | ✅ | – |
| TachiJ2K | 1.8.1 | ✅ | ✅ | ✅ |
| Yokai | 1.10.2 | ✅ | ✅ | ✅ |
| TachiSY | 1.13.2 | ✅ | ✅ | ✅ |

Not covered: filters, search, the extension's settings screen and related titles.
Some apps ask you to trust the extension before it loads.

### Extension 1.7 (library 1.7, not released yet)

Same checks with the 1.7 build (1.7.33, before 1.6.34 was merged in). Only the Mihon
preview has been tried, and only with the build declared as library 1.6, because that
preview refuses to load an extension declared as 1.7. It showed chapter thumbnails.
Apps on library 1.6 cannot run the 1.7 build: it crashed there when opening a title.

| App | Version | Browse and covers | Details and chapters | Reader |
|---|---|---|---|---|
| [Mihon](https://github.com/mihonapp/mihon) preview | 0.21.3-8334 | ✅ | ✅ | ✅ |

## How to add the repo

<a href="https://intradeus.github.io/http-protocol-redirector/?r=tachiyomi://add-repo?url=https://raw.githubusercontent.com/0x1e-dev/tach-extension-reignited/repo/index.min.json">
    <img alt="Install Kavita Repo" src="https://img.shields.io/badge/Click%20to%20Add%20Kavita%20Repo-49CC90?style=for-the-badge&labelColor=555555&color=49CC90&logo=android&logoColor=white">
</a>

Or copy & paste this URL into your instance (Suwayomi included):

```
https://raw.githubusercontent.com/0x1e-dev/tach-extension-reignited/repo/index.min.json
```

**Please, follow [our guide](https://wiki.kavitareader.com/guides/3rdparty/tachi-like/) for more detailed instructions with steps and screenshots.**

# Screenshots
<img src="https://files.catbox.moe/u41pb0.png" width="24%" alt="Komikku1"> <img src="https://files.catbox.moe/ixxs8u.png" width="24%" alt="Mihon1"> <img src="https://files.catbox.moe/j4cnlx.png" width="24%" alt="Komikku2"> <img src="https://files.catbox.moe/nbetf9.png" width="24%" alt="Mihon2">


# Requests

To request a new feature or bug fix, [create an issue](https://github.com/Kareadita/tach-extensions/issues/new/choose).

Please note that creating an issue does not mean that the feature will be added or fixed in a timely fashion, because the work is volunteer-based. Some features may also be impossible to do or prohibitively difficult to maintain.

If you would like to see a request fulfilled and have the necessary skills to do so, consider contributing!
Issues are up-for-grabs for any developer if there is no assigned user already.

# Contributing

Contributions are welcome!

Check out the repo's [issue backlog](https://github.com/Kareadita/tach-extensions/issues) for feature requests and bug reports.

To get started with development, see [CONTRIBUTING.md](./CONTRIBUTING.md).

It might also be good to read our [CODE_OF_CONDUCT.md](./CODE_OF_CONDUCT.md).

## License

Copyright 2015 Javier Tomás

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.

## Disclaimer

This project does not have any affiliation with the content providers available.

This project is not affiliated with Komikku/Mihon/Tachiyomi. Don't ask for help about these extensions at the official support means of Komikku/Mihon/Tachiyomi. All credits to the codebase goes to the original contributors.

The developer of this application does not have any affiliation with the content providers available.
