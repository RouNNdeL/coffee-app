# Coffee server

Keeps a copy of everything in the app. The phone works without it and sends its data whenever something changed and the server can be reached.

1. Put `compose.yaml` in a folder on the NAS. In it, set `user:` to yours (`id -u`, `id -g`).
2. In that folder: `mkdir data app`, then `(umask 077; openssl rand -hex 16 > secret; touch gemini.key)`. For Gemini to read pages and bags, put the key from https://aistudio.google.com/api-keys in `gemini.key`.
3. If the image is private: `docker login ghcr.io` with a token that can only read packages.
4. `docker compose up -d`. `docker compose logs` says where it listens.
5. In the app: Settings, Server, enter `<nas>:8420`, then the secret (`cat secret`). In a browser it's the password; the name can be anything.

**The secret** is all that protects the data, and the server doesn't start without one. Over plain http it can be read on the way, so don't open the port to the internet: use the VPN, or put https in front and enter the full `https://` address. A new secret: change the file, `docker compose restart`, and enter it on every phone.

**Data:** `data/copy.json` is the newest copy, `data/older/` holds the earlier ones (the last 20, one a day for a month, one a month for good). Backing up `data` backs up everything.

**Moving from another server:** copy its `data` folder before the first start.

**A new or empty phone:** enter the address and the secret; the app offers to restore.

**Going back to an earlier copy:** stop the server, copy the file from `data/older/` over `data/copy.json`, start it again. The app then asks which one to keep.

**Updating:** `docker compose pull && docker compose up -d`. App and server have the same version. A tag such as `v0.14.0` makes the image `0.14.0`, which is also `latest`. When the middle number of the version goes up (0.10 to 0.11), update the app and the server together.

**Building it by hand:** `nix develop -c gradle -p android :server:serverJar`, then `docker build -f server/Dockerfile android/server/build/libs`.

## A new version

Raise `versionName` and `versionCode` in `android/app/build.gradle.kts`, then tag that change `v` and the version: `jj tag set v0.14.1 -r @`, `jj git push --tag v0.14.1`. GitHub tests it, makes the server's image, and puts the app on the tag's release page.

Phones only take an update signed with the key they already know. Its path and password are in `~/.gradle/gradle.properties` as `signingKey` and `signingPassword`; GitHub has both as the repository secrets `SIGNING_KEY` (the file in base64) and `SIGNING_PASSWORD`. Keep a copy of both somewhere safe.

The server offers the phones what's in its `app` folder: the APK, the `output-metadata.json` Gradle writes beside it (its `outputFile` is the APK's name), and `news.txt` with what's new, one thing a line. The phones ask the next time they're used, and load it from the server. A new phone gets it from the server's page in the browser. When app and server have to change together, change the server first.
