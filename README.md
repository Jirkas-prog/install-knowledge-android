# Install Knowledge the APP

Read short, sourced articles on Android, flag what was new or useful, and test what you remember. The offline starter collection includes 33 Czech cards across 18 subjects, including 8 on advanced radio frequency engineering. Switch the interface between English and Czech in **Settings**. Articles stay in their original language.

[Download the Android 0.11.0 APK](https://github.com/Jirkas-prog/install-knowledge-android/releases/download/v0.11.0/Install-Knowledge-the-APP-Android-0.11.0.apk) · [Release notes](https://github.com/Jirkas-prog/install-knowledge-android/releases/tag/v0.11.0) · [Home Assistant companion 1.11.0](https://github.com/Jirkas-prog/home-assistant-addons/tree/main/install_knowledge)

![Install Knowledge on Android with reading recommendations and the Feed tab](store/install-knowledge-android/preview.jpg)

## Manage folders on Android

Tap the folder icon in Read, Feed or Library. Open a folder to read just its cards, including folders excluded from automatic suggestions. Use the role controls to choose reading, study or exclusion. Search for several folders and apply one choice to the visible results. Review or undo your changes before saving. Study cards enter the feed when learning is enabled.

Use the pencil to set a personal name on this phone for the current source and account. A personal name takes precedence over the shared name from Studio. Clear it to go back to the shared name. These choices do not rename a source file or change other readers’ permissions.

## Reading profiles, weights and progress

1. In Android, go to **Feed → Folders → Profiles → Create from selection**. Name the copy, for example “Exam prep”. Keep up to 12 profiles including Default. Each remembers its own selection, pins, learning preferences and view limit. Save and switch profiles above the feed.
2. In **Selection**, choose **By weight**. Type a value from 0 to 100 or use the slider. The percentage shows the relative share. Weights of 4, 3, 2 and 1 give the same distribution as 40, 30, 20 and 10. With enough eligible cards, the first ten include four, three, two and one respectively. Other folders take over as each runs out. A weight of zero excludes the folder from suggestions. Study folders participate only with learning on. Select **Intervals** for a fixed number of articles between lessons.
3. Pin up to eight folders above the feed. A pin opens a folder manually, even if skipped. It leaves the automatic selection unchanged.
4. In **Topics**, pause a topic for 7 or 30 days or resume it early. Pauses and the daily refresh time apply across a reader’s profiles for that source. Paused topics remain available in the library.
5. In **Progress**, see unopened cards and quiz accuracy by folder. Each answered card counts once, using its latest answer on this device. If missing, the reader uses the last answer recorded by Home Assistant in the past 90 days.

When reading from Home Assistant, save profiles to the reader account. Refresh the phone after changes in Studio. With other sources, preferences stay on the phone.

## Feed and learning

In **Settings → Feed and learning**, assign each available folder to **Fun**, **Study** or **Skip**. Enable study and choose 1–50 regular posts before each lesson. For example, 3 gives three articles, one question, then three more articles. A study-only selection works on its own. If the study deck runs out, regular reading continues. Unused lessons remain accessible in the library. On study cards, reveal the answer when ready and grade it yourself.

Choose **Unlimited** or a maximum of 1–100 visits per card. This is a cumulative limit. Opening a card manually also counts, browsing a shelf does not. Raising 1 to 2 lets a once-opened card return. Favorites can be exempt. The limit controls spontaneous recommendations, so you can still find the card yourself. With measurement off the server cannot count unsent visits. The phone can apply its own local history.

With Home Assistant as the source, the server prepares a separate order for each account at a configurable local time (03:00 by default). Changing settings or asking Studio to recalculate takes effect immediately. Refresh the phone to get the latest choices. Time zone, next run and the last calculation belong to that reader’s server profile. The initial counter uses only visits still present during the upgrade. Totals and the last favorite choice survive expiry of individual events. Clearing server history clears them and invalidates the learned order.

## Read in a web browser

**Studio is available only to Home Assistant administrators** (`panel_admin: true`). Readers sign in on Android with their reader name and password. As an administrator, open **Install Knowledge the APP → Open Web UI**, select a reader in **Users** and open **Reader**. Choose **Invisible** to preview their collection without adding activity, or **Visible** to save activity to that account. Use touch, the mouse wheel or arrow keys. When saving activity, wait for **Saved** before closing. The browser rebuilds reactions, review dates and the last available card from retained account history. [Setup and privacy](https://github.com/Jirkas-prog/home-assistant-addons/blob/main/install_knowledge/DOCS.md) · [Studio preview](https://raw.githubusercontent.com/Jirkas-prog/home-assistant-addons/main/docs/catalog/images/install_knowledge.png)

## Choose a section or open the full feed

**Read** is the home page every time you open the reader. Browse a row sideways, tap **See all** to expand it or pick a topic at the top. Try **For you**, **New to read**, **Curiosities**, **Everyday life** or **Relationships**. Browsing covers leaves cards unread. Open a card and swipe up or down to move within that section. Tap the arrow beside its name or **Read** to return to the rows.

**Feed**, the second icon in the bottom bar, opens the full collection in personalised order. It keeps its own place while you explore a section. Swipe up to advance one card or down to go back. A short drag previews a neighbouring card without recording a visit. On a long card, scroll to the end of the text and swipe again.

## Install or update

1. Use an Android 8.0 or newer phone or tablet with an up-to-date Android System WebView. Use the signed universal `Install-Knowledge-the-APP-Android-0.11.0.apk` file.
2. Open the APK and confirm installation in Android. If Android asks, allow installs for the app opening this file. You can revoke that permission afterwards.
3. Start reading offline without an account. For updates, install the new APK over the existing app. Android requires the same package (`cz.jirkas.installknowledge`) and signing identity to preserve your data.

**Android 0.11.0** (`versionCode` 15) works with existing accounts. Update Studio to 1.11.0 to sync profiles and weights.

## Try a short session offline

1. Open **Library → All** or **For me** with no topic or search filter. Tap **Picked for you** to start a **Quick read** of up to five cards. The first set starts with the oldest due review if you have one, then favours unread suggestions. **Another set** favours cards outside your recent sets.
2. Tap **Read more**, try to answer the question from memory, then tap **Show answer**. Compare your answer with the example. Choose **I got it wrong** on the left or **I got it right** on the right to schedule a review. You can continue straight to the next card or return to the current one.
3. Open **Insights → On this phone** to see how many cards you opened, rated with a thumb or saved with a heart in the current collection. Each card counts once per category. Tap **Review now** when cards are due. Otherwise, the next scheduled date appears if you have one. All of this works without an account.

## Read and review

Tap **Read more** for the explanation, question and sources. Source links open in your browser. Rate the card on the right or use the same controls along the bottom of the detail.

Tap **Aa** on a card, in an article or in a question, or open **Settings → Appearance**. Select **Studio**, **Desk**, **Dock** or **System**. System follows the phone’s dark or light preference using Studio or Desk. Choose a text size separately. Tap **Quiz** to open the question directly, the magnifying glass to search the library, or the subject on the cover to filter the feed.

The companion’s toolbar stores its own appearance in your browser. The APK includes the Inter typeface and its OFL license, the launcher art and all cover images. Topic illustrations are visual cues only.

| Controls on the right | Thumbs up | Thumbs down |
| --- | --- | --- |
| Upper green pair | I knew this and learned more | I knew this and gained nothing new |
| Lower red pair | This was new and useful | This was new and unhelpful |

Tap the same thumb again to undo your rating. The heart saves an especially useful card independently of the rating.

On cards with study information, expand **Level** beside the skill in the article detail. Level 1 needs no specialist knowledge, level 2 applies basic ideas or takes several steps, and level 3 assumes subject knowledge. The panel lists the key concepts, prerequisites and alternative names or abbreviations. The level describes the card. Your own review date is scheduled separately.

In **Library**, try searching for a concept or an abbreviation such as `IM3`. Search covers the title, summary, body, topic, folder, tags and all three study lists. It ignores case and diacritics. The question and solution stay out of the search index. Combine the search with a topic and filters such as **Favourites** or **Unread**. After opening a result, use Android’s Back button to return to the filtered list at the same scroll position.

## Connect a collection

Keep the starter collection and one downloaded feed. Choose **Settings → Connect a source** or **Change connection**. Select **Sign in** for Home Assistant or **Check and connect** for GitHub and Samba. To refresh the active downloaded collection without leaving **Library**, tap the circular arrow (**Refresh articles**). Your search and filters stay in place. You can also use **Settings → Refresh** or enable a check when opening the reader after six hours. A validated download replaces the previous snapshot. Temporary network failures leave it available offline.

| Source | Setup |
| --- | --- |
| GitHub | Put `feed.json` in your repository. For `owner/library`, branch `main` and directory `reading`, the file is `reading/feed.json`. Leave the branch blank for the default branch and the directory blank for the root. Public repositories need no token. For private repositories, grant a fine-grained token [read-only Contents access](https://docs.github.com/en/rest/repos/contents#get-repository-content) to that repository alone. |
| Samba / NAS | For `smb://nas.local/Books/reading/feed.json` use host `nas.local`, share `Books`, directory `reading` and a read-only account. Supply the domain if needed. The client requires signed SMB 2.0.2–3.0.2. File contents travel without SMB encryption, so use a trusted network or VPN. Shares requiring encryption are incompatible. |
| Home Assistant | Sign in with a reader name and password from Studio. This loads your permitted articles and connects analytics to the same reader. |

### Try the Czech topic feeds

In **Settings → Connect a source → GitHub**, use repository `Jirkas-prog/install-knowledge-android` and branch `main`. Copy one directory below into the directory field. These feeds are public. Leave the token blank.

| Directory | Contents | File |
| --- | --- | --- |
| `content/sections/spolecne` | All three sections, 9 cards | [Combined feed](content/sections/spolecne/feed.json) |
| `content/sections/kuriozity` | Kuriozity, 3 cards | [Curiosities](content/sections/kuriozity/feed.json) |
| `content/sections/ze-zivota` | Ze života, 3 cards | [Everyday life](content/sections/ze-zivota/feed.json) |
| `content/sections/vztahy` | Vztahy, 3 cards | [Relationships](content/sections/vztahy/feed.json) |

Connecting a feed replaces the downloaded collection. To keep your current connection, try these cards in the built-in collection instead. The combined feed is a subset of the starter collection and keeps the original IDs.

Open a card in **Read** to stay in its section. When a refresh moves a card to a different topic or removes its matching tag, the open topic selection drops that card. Return to **Read** to see additions. **Feed** always includes the full active collection.

To export these four folders locally, run `python content/sections.py --write --output my-feeds`. The exporter refuses to overwrite different files in a custom destination. In a source checkout, `python content/sections.py --check` compares the generated files with [the starter collection](content/feed.json). Use `python content/sections.py --write` after editing the original cards.

### Set up a reader in Home Assistant Studio

1. Install the [companion](https://github.com/Jirkas-prog/home-assistant-addons/blob/main/install_knowledge/DOCS.md). As a Home Assistant administrator, open Home Assistant over trusted HTTPS and choose **Install Knowledge the APP → Open Web UI → Users**.
2. Choose **Add user**. Enter a unique **Name** (1–64 characters, including spaces and accents) and a separate **Password** (12–128 characters). Keep your Home Assistant password private. For an imported reader, choose **Edit → New password → Save changes**. Recreating a reader with the same name starts a separate history.
3. For a new reader, select at least one folder and choose **Create account**. Use `starter` for all 33 cards, `starter-rf` for the eight RF cards or `starter-world` for the other 25. For your own collection, put a feed in `/share/install_knowledge/science/feed.json` and grant access to `science`. Folder access in Studio is separate from network share permissions.

### Sign in on Android

1. Choose **Settings → Connect a source → Home Assistant**. If you already have a source, choose **Change connection**. To keep the starter, GitHub or Samba as your source and use the account for analytics and feedback, choose **Settings → Sign in for analytics only**.
2. Check **Add-on URL**. The suggested address is `https://homeassistant.local:8765`. If needed, enter the add-on’s own HTTPS address on your private network or VPN. The Home Assistant dashboard address and its Ingress path serve the browser only.
3. Enter the reader’s **Name** and **Password** and tap **Sign in**. Leading and trailing spaces in passwords count. If already signed in for analytics, choose Home Assistant as the source and tap **Load articles from this account**. To change the reader or server, use **Settings → Sign out** first.

**How the phone checks the server.** Android sends a one-time [SCRAM-SHA-256-PLUS](https://www.rfc-editor.org/rfc/rfc7677) proof bound to the [TLS certificate](https://www.rfc-editor.org/rfc/rfc5929). The password stays on the phone during sign-in. With the built-in self-signed certificate, the add-on receives the reader name before authentication finishes. The phone verifies the server’s signature before accepting a session and pins that certificate for subsequent requests. A proxy that substitutes its own certificate breaks this check. If the certificate changes, verify the change with the administrator before signing out and signing in again.

**Access changes.** The server checks folder permissions on each request. Android searches the downloaded copy and can still show it offline while the session is valid. Refresh the collection to apply changes. If the session expires or the server rejects it, the phone removes the Home Assistant copy, unsent events and feedback draft. A temporary connection failure leaves them in place.

### Why this card?

Select **Home Assistant** as your article source for recommendations from the companion. With the starter collection, GitHub or Samba, **For me** uses local ratings, favours unread cards and mixes topics. Signing in for analytics only keeps that local ordering.

1. In **Settings**, tap **Sync analytics** and check **Events pending** if you have been offline. Syncing alone updates the statistics.
2. In **Library**, tap **Refresh articles**, or tap **Refresh** under **Settings → Article source**. The reader also tries to send pending events before requesting the feed. A failed transfer can leave recent actions out of the new order.
3. Open **Library → For me** to see the list from the top. Tap the short reason on a card, such as **Your interests** or **Next step**, to open **Why now?** The same explanation appears under **Why this card?** in the detail. It reflects the last successful refresh. **Revisit** means you have seen the card before. The phone schedules the review date separately.

If the server changes the order during reading, the app keeps your current card while it is available. In **Feed**, new suggestions follow it without repeating the cards you just passed. After reopening the app, tap **Feed** to continue from your last available card.

The server uses only the signed-in reader's retained activity on currently accessible Home Assistant cards. It separates interest from familiarity.

| Rating | Effect on the server |
| --- | --- |
| Green up (`kp`) | Useful, with some prior knowledge |
| Green down (`kn`) | Familiar with no added value. Leaves interest in the subject intact |
| Red up (`np`) | A stronger positive signal for new material |
| Red down (`nn`) | A negative interest signal for new material |
| Heart | The strongest positive interest signal. Takes precedence over a thumb for interest while active |

A small [content-based model](https://developers.google.com/machine-learning/recommendation/content-based/basics) uses topics, folders, skills, concepts and tags. Older thumbs carry less weight for interest. An active heart keeps its weight while the event remains in history. For cards with study information, up to three recent self-assessments take precedence over a thumb when estimating familiarity. Reading time and gestures do not count as evidence of recall.

**After a missed question**, the server may suggest an accessible card that teaches a missing prerequisite. For example, the starter card on inflation explains which number to use as the base of a percentage in the false alarm question. A previously seen explanation can regain priority if the miss came after you last visited or attempted that explanation. Any previously seen card needs a gap of at least six hours since its last visit or attempt to receive priority. Opening a solution alone does not count as an attempt.

**When a card returns.** The phone schedules **Library → Review** locally, even with analytics paused. A miss resets the interval to one day. Consecutive successes give 1, 3, 7, 14 and then 30 days. The server ranks **For me** separately, using the account's history. It combines successive self-assessments of the same card less than six hours apart, keeping the latest. Each gap between successive attempts on the same card adds one training interval. Once the account has at least four such intervals across accessible cards, a recall estimate above 0.76 can delay priority after a success, up to twice the base interval. This rule leaves your phone's review date unchanged. The estimate has not been validated against real readers.

**What comes first.** While unseen cards remain, a review or a useful prerequisite can move ahead of them at positions 3, 9, 15 and every sixth position through 57. The first 60 positions also balance folders and limit repetition. Every fourth position favours less represented subjects. Once you have seen everything, the server favours useful reviews and cards you have not visited recently. Cards marked with either thumb down stay accessible but lose review priority. A previous visit alone does not mean you know the material.

## Send a suggestion

Tap the envelope beside Search or open it from an article or quiz. Write one line, for example “Could the next card show a worked example?” Close with **×** or **Back** to return to the same place and keep the draft. Open the envelope again to continue. **Cancel** discards the draft. If sending fails, you can retry.

When you sign in, the phone can save a draft encrypted with an Android Keystore key for that reader. Sending the suggestion or signing out clears the draft. You can type while signed out, but sending requires a reader account.

**Send** saves the suggestion to your reader account even when reading activity measurement is off. To keep GitHub or Samba as your source, use **Settings → Sign in for analytics only**. The app includes the time you opened the form, the screen, section and source type. For an open article, the context can include its identifier, title, topic and position, even for private GitHub or Samba feeds. It leaves out feed addresses, credentials and search terms. Keep secrets out of the text itself.

Administrators can read submitted suggestions in Studio under **Feedback** for the selected reader. Exporting or erasing reading history leaves suggestions in place.

## Reading data and privacy

**While signed out**, the phone keeps local ratings, favourites, reading position, seen cards and review dates without recording new analytics events. **After sign-in**, measurement is on unless previously paused. When enabled, events from **all article sources** go to the selected reader account. Changing or removing the article source keeps the account signed in. Local progress is separate for each reader and source, so it may look different when you sign in or out.

**Web reader activity** is independent of the phone’s measurement setting. In Studio, administrators start in **Invisible** mode. They can see the selected reader’s feed and results without saving views, reactions or answers. Feedback is disabled in this mode. **Visible** mode saves activity to the selected reader and can affect recommendations. Browsing covers leaves cards unread. Opening the dashboard alone adds no reading events.

**After losing access to a folder**, refresh the Home Assistant collection and reopen **Insights**. The summary includes only available cards, their visits and related days, sessions and topics. Export and erasure still cover your entire retained history, including events for cards you can no longer open.

- **Server history** in **Insights** adds the selected source’s account statistics below the offline counts, including visits, returns, foreground and estimated active time, holds before swiping, skips, depth, menu choices, link taps and recall attempts. Touch coordinates, search text, article bodies and credentials are excluded from events. Identifiers, topics and timing can still reveal interests.
- **Measure reading activity** controls new collection. Existing queued events can still sync. Offline events wait in app-private SQLite storage until the server confirms receipt. Retries reuse event IDs. The phone's event table and each server account are pruned to 90 days and 50,000 events.
- **Upgrading from 0.1** keeps old events on the phone within those limits. Under **Settings**, choose **Transfer old events** to queue the remaining history from all sources for the signed-in reader, or **Erase old local history** to delete it. Signing in alone never transfers it.
- **Export events as JSONL** syncs this phone’s queue first, then downloads the account’s history across sources. Keep the file private.
- **Erase server history** affects the whole account. Pause measurement on all devices and sync the other devices first so they cannot later resend old events. When you confirm, this phone immediately discards its pending events, then requests deletion on the server. Events recorded afterwards stay eligible for upload. Local ratings, favourites, review dates and untransferred version 0.1 history survive.

  **If the server does not confirm deletion**, a connection failure may have interrupted the request or the reply. The phone neither restores those events nor retries the deletion automatically. Reconnect and check server history before confirming another deletion. A new request also covers events that arrived in the meantime.
- **Sign out** removes this phone’s session, unsent queue, feedback draft and any saved Home Assistant feed. The app asks the server to revoke this device’s session. If the server cannot confirm, the session may remain valid until expiry. A password reset in Studio ends all phone sessions for that reader. Signing out leaves server history and any saved GitHub or Samba connection intact.

Each sign-in creates a random session credential valid for up to 30 days. The phone stores it with AES-GCM protection using an [Android Keystore](https://developer.android.com/privacy-and-security/keystore) key. The app saves neither the reader password nor its hash. The feed cache and SQLite files are app-private without additional app-level encryption. Android app backup is disabled. Clearing app storage removes local data. Protect the companion database and server backups separately.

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
./android/tools/test-analytics.ps1
python build.py --init-signing
```

The source tests exercise sign-in against a local HTTPS test server and verify that an invalid server signature is rejected. The analytics tests use a simulated server and queue to check successful and interrupted erasure, access denial, account changes and events recorded during deletion. They require no account or running Home Assistant instance.

Use `--init-signing` only for your first independent build. Keep `local/signing` private and backed up. Run `python build.py` for later builds. The signed APK is written to `dist`. A build signed with your own key cannot update the official installation. For the browser UI tests, make Playwright available to Node.js and run `node tests/ui.cjs`, `node tests/home.cjs`, `node tests/scroll.cjs` and `node tests/feedback.cjs`. Optionally point `QA_CHROME` at a local Chromium executable.

## Terms and dependencies

Use feeds and source material you have permission to access and share. Check the original references before relying on a card. Third-party components retain their own licenses. See the [third-party notices](android/tools/THIRD_PARTY_NOTICES.txt) and [jcifs-ng 2.1.10 source](https://repo.maven.apache.org/maven2/eu/agno3/jcifs/jcifs-ng/2.1.10/jcifs-ng-2.1.10-sources.jar). To relink with a compatible modified library, replace its JAR in `android/lib`, update the matching digest in `android/tools/deps.ps1` and build with your own key.

## Artwork and typography

The preview uses the included sample collection. The swallow icon and RF illustrations were created with ImageGen. They illustrate topics and do not represent actual measurements or wiring diagrams. The Dock background comes from Jirka Store. [Inter](android/ui/OFL-Inter.txt) ships under the SIL Open Font License.
