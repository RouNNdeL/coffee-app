# Coffee server

Keeps a copy of everything in the app. The phone works without it and sends its data whenever something changed and the server can be reached.

1. Put `compose.yaml` and `coffee-server.jar` in one folder on the NAS.
2. `touch gemini.key && chmod 600 gemini.key`, and put the key from https://aistudio.google.com/api-keys in it if you want Gemini to read pages and bags. Then `docker compose up -d`
3. Open `http://<nas>:8420` in a browser: it says "Nothing here yet".
4. In the app: Settings, Server, enter `<nas>:8420`.

There is no password: anyone in your network can read the data. Don't open the port to the internet, use the VPN.

**Data:** `data/copy.json` is the newest copy, `data/older/` holds the earlier ones (the last 20, one a day for a month, one a month for good). Backing up `data` backs up everything.

**A new or empty phone:** enter the address; the app offers to restore.

**Going back to an earlier copy:** stop the server, copy the file from `data/older/` over `data/copy.json`, start it again. The app then asks which one to keep.

**Building it:** `./dev gradle -p android :server:serverJar`, the file is in `android/server/build/libs/`.
