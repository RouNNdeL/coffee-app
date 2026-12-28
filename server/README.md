# Coffee server

A small Go program without dependencies. Keeps a copy of everything in the app. The phone works without it and sends its data whenever something changed and the server can be reached.

1. Put `compose.yaml` and `.env.example` in a folder on the NAS, the second one as `.env` (`chmod 600 .env`). In `compose.yaml`, set `user:` to yours (`id -u`, `id -g`).
2. In that folder: `mkdir data`, and fill in `.env`. `compose.yaml` is set up for Gemini. Any other provider or local model with an OpenAI-compatible API works too, with its address and model name in `LLM_URL` and `LLM_MODEL`. For one that needs no key, put any word there.
3. `docker compose up -d`. `docker compose logs` says where it listens.
4. In the app: Settings, Server, enter `<nas>:8420`, then the secret. In a browser it's the password; the name can be anything.

**Several phones:** each phone puts its changes and the others' together. The server only makes sure that a copy is replaced by a phone that knows it, and otherwise refuses with 409, so nothing is overwritten unseen.

**The secret** is all that protects the data, and the server doesn't start without one. Over plain http it can be read on the way, so don't open the port to the internet: use the VPN, or put https in front and enter the full `https://` address. A new secret: change `.env`, `docker compose up -d`, and enter it on every phone.

**Data:** `data/copy.json` is the newest copy, `data/older/` holds the earlier ones (the last 20, one a day for a month, one a month for good). Backing up `data` backs up everything.

**Moving from another server:** copy its `data` folder before the first start.

**A new or empty phone:** enter the address and the secret; the app offers to restore.

**Going back to an earlier copy:** stop the server, copy the file from `data/older/` over `data/copy.json`, start it again. The app then asks which one to keep.

**Updating:** `docker compose pull && docker compose up -d`. App and server have the same version. A tag such as `v0.15.0` makes the image `0.15.0`, which is also `latest`. When the middle number of the version goes up (0.10 to 0.11), update the app and the server together.

**Building it by hand:** `docker build server`. Without Docker: `nix develop -c go -C server build`. Tests: `nix develop -c go -C server test ./...`.

## A new version

Raise `versionName` and `versionCode` in `android/app/build.gradle.kts`, then write what's new in `server/app/news.txt`, and tag that change `v` and the version: `jj tag set v0.15.2 -r @`, `jj git push --tag v0.15.2`. GitHub tests it, puts the app on the tag's release page, and makes the server's image with the app in it.

Phones only take an update signed with the key they already know. Its path and password are in `~/.gradle/gradle.properties` as `signingKey` and `signingPassword`; GitHub has both as the repository secrets `SIGNING_KEY` (the file in base64) and `SIGNING_PASSWORD`. Keep a copy of both somewhere safe.

The app is part of the server's image, so updating the server also offers it to the phones. They ask the next time they're used, show what's new from `server/app/news.txt` (one thing a line, rewritten for every version), and load it from the server. A new phone gets it from the server's page in the browser. An image built by hand has no app in it, unless the APK and the `output-metadata.json` Gradle writes beside it are put in `server/app` first.
