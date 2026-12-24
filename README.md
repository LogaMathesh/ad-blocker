# Ad Blocker 🛡️

An ad blocker for Android **apps**, not just the browser. No root and no account.

I made it because every second card in my news app was an ad. In 50 cards it went from **27 ads to 3**.

### [⬇️ Download the app (APK)](https://github.com/LogaMathesh/ad-blocker/releases/latest/download/ad-blocker.apk)

Under 1 MB, for Android 10 and newer.

<p>
  <img src="docs/home.png" width="240" alt="Home screen with blocking turned on">
  <img src="docs/log.png" width="240" alt="Log showing a blocked ad domain">
  <img src="docs/dark.png" width="240" alt="Home screen in dark mode">
</p>

## Install it

1. Download the APK on your phone and open it.
2. Your phone will ask if you want to allow installs from your browser. Allow it. Play Protect may also warn you, because the app isn't from the Play Store.
3. Open **Ad Blocker** and tap **Turn on**. Android asks about a VPN connection, so tap **OK**. ([Why a VPN?](#is-it-safe))
4. Tap **Get the bigger list**. It goes from 68 to about 100,000 blocked domains.

**Good to know**
- If your phone uses **Private DNS**, turn it off, or ads will get around the blocker. The app warns you about this.
- Android allows one VPN at a time, so it can't run next to another VPN app.
- You can add an on/off button to your Quick Settings.

### Optional: the ad skipper

Some ads can't be blocked, so this part gets past them for you. It swipes past ad cards in Inshorts and presses **Skip** on YouTube.

Tap **Open Accessibility settings** in the app and turn on **Ad Blocker: ad skipper**. If Android says it's a restricted setting, go to Settings → Apps → Ad Blocker → ⋮ → **Allow restricted settings**, then try again.

## Which apps is it good for?

| App | Does it work? |
|---|---|
| **Inshorts** | ✅ Tested on a real phone. About 9 in 10 ads gone. |
| **Free games** | 👍 Should work well. "Watch an ad for a reward" stops working too. |
| **News, weather, scanner and photo apps** | 👍 Should work well. Most use Google ads. |
| **YouTube** | 🧪 Experimental. It should press Skip for you, but I haven't tested it on real YouTube yet. It can't remove ads you can't skip. |
| **Instagram, Facebook, X, Spotify** | ❌ No. Their ads come from the same servers as everything else. |

👍 means it should work because of how those apps load ads, but I haven't tested them. If you try one, [tell me how it went](https://github.com/LogaMathesh/ad-blocker/issues).

**App acting weird?** Open **Apps** and switch it off there. I'd do that for banking and payment apps anyway.

## Is it safe?

Here is what it can and can't see.

- **The VPN stays on your phone.** There's no VPN server. The app only sees the *names* of the sites your apps look up (like `ads.example.com`), and it blocks the ad ones. It can't see pages, messages or passwords.
- **Nothing is sent to me.** There are no accounts, no analytics and no ads. The log is kept in memory and disappears when the app closes.
- **It downloads one thing:** the bigger blocklist, from GitHub, and only when you tap the button.
- **The ad skipper is the sensitive part.** Accessibility access lets an app read the screen and tap for you. It's limited to Inshorts and YouTube, and what it reads isn't saved or sent. It's off until you turn it on, and the blocker works without it.
- **You can check all this.** The code is right here, and it's small.

**The honest part:** this is a hobby project. Nobody has done a security audit. Only download it from this page, because a copy from somewhere else could have been changed. The SHA-256 of each download is on the [release page](https://github.com/LogaMathesh/ad-blocker/releases/latest).

Ads pay for a lot of free apps. If you love one, consider paying for it. Skipping ads may also go against some apps' terms, so that's your call.

## Did it really work?

<img src="docs/chart.svg" width="560" alt="Ads in 50 Inshorts cards: 27 with the blocker off, 3 with it on">

Read the [full test report](docs/test-report.md), including what I haven't tested.

## Build it yourself

You need Windows, Android Studio and JDK 17. There's no Gradle.

```powershell
powershell -ExecutionPolicy Bypass -File build.ps1
```

The app ends up in `out\ad-blocker.apk`. The code is in [`blocker`](blocker), and [`tests`](tests), [`testads`](testads) and [`standin`](standin) are only for testing.

## Thanks

The bigger blocklist is [HaGeZi's DNS Blocklists](https://github.com/hagezi/dns-blocklists) (Light). The app downloads it from there, so it isn't included here.

Built with help from [Claude Code](https://claude.com/claude-code).
