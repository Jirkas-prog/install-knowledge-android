# Install Knowledge the APP

Read short, sourced articles on Android, flag what was new or useful, and test what you remember. The offline starter collection includes 24 Czech cards across 15 subjects, with eight on advanced radio frequency engineering. Switch the interface between English and Czech in **Settings**. Articles stay in their original language.

[Download the Android 0.3.0 APK](https://github.com/Jirkas-prog/install-knowledge-android/releases/download/v0.3.0/Install-Knowledge-the-APP-Android-0.3.0.apk) · [Release notes](https://github.com/Jirkas-prog/install-knowledge-android/releases/tag/v0.3.0) · [Home Assistant companion 1.2.0](https://github.com/Jirkas-prog/home-assistant-addons/tree/main/install_knowledge)

![Install Knowledge the APP on Android showing sample reading cards, the library and reading statistics](https://raw.githubusercontent.com/Jirkas-prog/install-knowledge-android/main/store/install-knowledge-android/preview.jpg)

## Install or update

1. Use an Android 8.0 or newer phone or tablet with an up-to-date Android System WebView. Download the signed universal APK above.
2. Open the APK and confirm installation in Android. If Android asks, allow installs for the app opening this file. You can revoke that permission afterwards.
3. Start reading offline without an account. For updates, install the new APK over the existing app. Android requires the same package (`cz.jirkas.installknowledge`) and signing identity to preserve your data.

**Upgrading from 0.2.0?** Android 0.3.0 (`versionCode` 3) uses the same package and reading history. Update the Home Assistant companion from 1.1.0 to 1.2.0 in place, keep your reader account and refresh your feed. Android 0.2.0 can read the new server order but cannot show its explanations or search the new study fields. Android 0.3.0 also reads older feeds. Missing fields are simply omitted.

## Read and review

Swipe up or left for the next card and down or right to go back. On tall cards, scroll vertically to read and swipe sideways to change cards. Open the detail to read the explanation, follow sources in your browser and try the recall question before revealing the answer. Self-assessment schedules the next review in **Library**.

| Controls on the right | Thumbs up | Thumbs down |
| --- | --- | --- |
| Upper green pair | I knew this and learned more | I knew this and gained nothing new |
| Lower red pair | This was new and useful | This was new and unhelpful |

Tap the same thumb again to undo your rating. The heart saves an especially useful card independently of the rating.

On cards with study information, expand **Level** beside the skill in the article detail. Level 1 needs no specialist knowledge, level 2 applies basic ideas or takes several steps, and level 3 assumes subject knowledge. The panel lists the key concepts, prerequisites and alternative names or abbreviations. The level describes the card. Your own review date is scheduled separately.

In **Library**, try searching for a concept or an abbreviation such as `IM3`. Search covers the title, summary, body, topic, folder, tags and all three study lists. It ignores case and diacritics. The question and solution stay out of the search index.

## Connect a collection

Keep the starter collection and one downloaded feed. Choose **Settings → Connect a source**, enter the connection details and tap **Check and connect**. Use **Refresh** manually or enable a check when opening the reader after six hours. A validated download replaces the previous snapshot. Temporary network failures leave it available offline.

| Source | Setup |
| --- | --- |
| GitHub | Put `feed.json` in your repository. For `owner/library`, branch `main` and directory `reading`, the file is `reading/feed.json`. Leave the branch blank for the default branch and the directory blank for the root. Public repositories need no token. For private repositories, grant a fine-grained token [read-only Contents access](https://docs.github.com/en/rest/repos/contents#get-repository-content) to that repository alone. |
| Samba / NAS | For `smb://nas.local/Books/reading/feed.json` use host `nas.local`, share `Books`, directory `reading` and a read-only account. Supply the domain if needed. The client requires signed SMB 2.0.2–3.0.2. File contents travel without SMB encryption, so use a trusted network or VPN. Shares requiring encryption are incompatible. |
| Home Assistant | Connect to the HTTPS address of your own **Install Knowledge the APP** companion. This also pairs the analytics account. See the steps below. |

### Home Assistant accounts and permissions

1. Follow the [companion setup guide](https://github.com/Jirkas-prog/home-assistant-addons/blob/main/install_knowledge/DOCS.md). Give each reader a unique account ID, a random dedicated token and only the folders they may read. Grant `starter` to try the sample collection, or `science` for `/share/install_knowledge/science/feed.json`. Use the same account token on your own devices to share history.
2. In Android, choose Home Assistant as the source, or use **Settings → Connect analytics** to keep your current articles. Use an account with at least one readable collection. Enter the base address, such as `https://homeassistant.local:8765`, and the companion account token. Keep your Home Assistant login and long-lived access token private.
3. For the default self-signed certificate, copy the 64 hexadecimal digits of the SHA-256 certificate fingerprint from the trusted companion log. The app checks this fingerprint before sending credentials. Leave it blank only if Android trusts the certificate and the hostname matches. Use a private network or VPN.

The server checks access on each request and builds the feed and search results from permitted folders only, following [OWASP authorization guidance](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html). Android searches the downloaded collection locally. Changed permissions take effect on refresh. A device that is offline can still read its existing copy. An authorization denial during refresh removes the saved Home Assistant feed.

### Why this card?

Open a Home Assistant card to see **Why this card?** The companion sends one reason with each card. It may suggest a familiar subject, a next step, a prerequisite worth practising, a subject to explore, a previously viewed card or a general mix. The explanation describes the last refresh. Sync your activity and refresh the feed to see a new order.

The server uses only the signed-in reader's retained activity on currently accessible Home Assistant cards. It separates interest from familiarity.

| Feedback | Effect on the server |
| --- | --- |
| Green up (`kp`) | Useful, with some prior knowledge |
| Green down (`kn`) | Familiar with no added value. Leaves interest in the subject intact |
| Red up (`np`) | A stronger positive signal for new material |
| Red down (`nn`) | A negative interest signal for new material |
| Heart | The strongest positive interest signal. Takes precedence over a thumb for interest while active |

A small [content-based model](https://developers.google.com/machine-learning/recommendation/content-based/basics) uses topics, folders, skills, concepts and tags. Logistic regression updates one example at a time in fixed order, following the [single-example gradient update](https://developers.google.com/machine-learning/crash-course/linear-regression/hyperparameters). A separate rule uses the **latest three self-assessed recall attempts per card**, newest first, in place of the thumb's familiarity signal. A missed question can bring forward a card covering a prerequisite. Reading time and touch duration have no effect on ranking. No recommendation accuracy or probability of mastery has been established.

Unseen cards come first. When another accessible card teaches a prerequisite, the server can put that foundation earlier. For example, the starter card on inflation explains the percentage base used in the false alarm question. This preference never locks a card. The first 60 positions balance folders and reduce repetition, even without any reader history. Every fourth position favours less represented subjects when available. This [re-ranking step](https://developers.google.com/machine-learning/recommendation/dnn/re-ranking) can change the initial order. For the phone's starter, GitHub and NAS collections, **For me** still uses local rules based on ratings, favourites and unread cards. Connecting analytics alone does not apply the server model to those collections.

## Reading data and privacy

**Before pairing**, the app keeps your ratings, favourites, reading position, seen cards and review schedule on the device. It records no new analytics events. **After pairing**, measurement is enabled by default unless previously paused. When enabled, events from **all article sources** go to your chosen Home Assistant account. Changing or removing the article source keeps analytics connected.

- **Insights** shows the selected source's server summary, including visits, returns, foreground and estimated active time, holds before swiping, skips, depth, menu choices, link taps and recall attempts. Touch coordinates, search text, article bodies and credentials are excluded from events. Identifiers, topics and timing can still reveal interests.
- **Measure reading activity** controls new collection. Existing queued events can still sync. Offline events wait in app-private SQLite storage until the server confirms receipt. Retries reuse event IDs. The phone's event table and each server account are pruned to 90 days and 50,000 events.
- **Upgrading from 0.1** keeps old events on the phone within those limits. Under **Settings**, choose **Transfer old events** to queue the remaining history from all sources for the paired account, or **Erase old local history** to delete it. Pairing alone never transfers it.
- **Export events as JSONL** downloads the account's history across sources. Keep the file private. **Erase server history** clears the account across devices and discards this phone's queue after confirmation. Pause collection and sync other devices first so they cannot resend pending events. Local ratings and review dates survive deletion.
- **Disconnect analytics account** removes the pairing, unsent queue and any saved Home Assistant feed from this phone. Disconnect before switching accounts or servers. Disconnecting or uninstalling leaves server history intact. Clearing Android app storage removes local data.

Connection secrets are protected with AES-GCM and an [Android Keystore](https://developer.android.com/privacy-and-security/keystore) key. The feed cache and SQLite files are app-private without additional app-level encryption. Android app backup is disabled. Protect the companion database and server backups separately.

## Write a feed

Copy [content/feed.json](content/feed.json) and keep stable, unique article IDs. Use UTF-8 without a BOM, `version` 1, 1–1,000 articles and a maximum of 4 MiB. Each article needs `id`, `topic`, `title`, `summary`, `body`, `question`, `answer` and one to five `sources` with a title and HTTPS URL. Optional `tags` hold up to 12 short labels of 1–48 characters each. Use plain text. Check the structure with `python content/validate.py path/to/feed.json` and verify the factual claims and references separately.

Keep the same ID and folder for corrections, improved wording and labels. A card has one question. Give it a new ID when replacing the learning objective or testing a substantially different question, so earlier attempts and review dates are associated with the right material.

An optional `learning` object adds study information. Here is a fragment for an article on measuring stellar distances.

```json
{
  "tags": ["astronomy", "measurement", "geometry"],
  "learning": {
    "level": 2,
    "skill": "calculate",
    "concepts": ["annual parallax", "distance in parsecs"],
    "prerequisites": ["unit conversion"],
    "aliases": ["stellar parallax", "pc", "mas"]
  }
}
```

If supplied, `learning` requires exactly these five fields. Choose an integer `level` from 1 to 3 and a `skill` from `interpret`, `calculate`, `diagnose`, `compare`, `explain` or `design`. Use 1–3 concepts, 0–3 prerequisites and 0–4 aliases. Use empty arrays for unused lists. Each label is printable text of 1–48 characters. Avoid duplicates in a list and keep concepts separate from their own prerequisites. Reuse the same term across cards when one teaches what another requires. Following the distinction between [preferred and alternative labels in the W3C SKOS Primer](https://www.w3.org/TR/skos-primer/), aliases support search only. The companion generates recommendation reasons.

Run `python content/audit.py` for the stricter checks used for the curated set. It reports shared vocabulary, missing connections, learning sequences and circular prerequisites. The four-to-six tag limit and advanced RF requirement are editorial choices for this collection. Use `content/validate.py` to check a general feed.

## Build and test on Windows

Use PowerShell 7, Python 3.9+, JDK 17, Android SDK Platform 34 and Build Tools 34.0.0. Set `JAVA_HOME` and `ANDROID_HOME` to your installations. Run from the repository root.

```powershell
./android/tools/deps.ps1 -Tests
python content/validate.py
./android/tools/test-sources.ps1
python build.py --init-signing
```

Use `--init-signing` only for your first independent build. Keep `local/signing` private and backed up. Run `python build.py` for later builds. The signed APK is written to `dist`. A build signed with your own key cannot update the official installation. For the browser UI tests, make Playwright available to Node.js and run `node tests/ui.cjs`. Optionally point `QA_CHROME` at a local Chromium executable.

## Terms and dependencies

Use feeds and source material you have permission to access and share. Check the original references before relying on a card. Third-party components retain their own licenses. See the [third-party notices](android/tools/THIRD_PARTY_NOTICES.txt) and [jcifs-ng 2.1.10 source](https://repo.maven.apache.org/maven2/eu/agno3/jcifs/jcifs-ng/2.1.10/jcifs-ng-2.1.10-sources.jar). To relink with a compatible modified library, replace its JAR in `android/lib`, update the matching digest in `android/tools/deps.ps1` and build with your own key.
