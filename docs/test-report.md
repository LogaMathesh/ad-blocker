# Test report

Tested on 24 and 25 December 2026.

## The main result

I scrolled through 50 cards in Inshorts with the blocker off, then 50 with it on, and counted the ads by eye from screenshots.

| | Blocker off | Blocker on |
|---|---:|---:|
| Full-page ads | 13 | 2 |
| Banner ads | 13 | 0 |
| Sponsored stories | 1 | 1 |
| **Total in 50 cards** | **27** | **3** |

That's **about 89% fewer ads**. I then turned the blocker off again, and the ads came back: 9 in the next 15 cards.

The 3 ads that got through were two full-page ads and one sponsored story that the blocklist didn't catch. I added the ad skipper afterwards to deal with these.

- **Phone:** a Samsung phone with Android 16
- **App tested:** Inshorts 6.14.00
- **Blocker:** version 1.0, with the small list of 68 domains
- **What was blocked:** only Google ad domains, mostly `pubads.g.doubleclick.net`, `pagead2.googlesyndication.com` and `googleads.g.doubleclick.net`

The feed changes all the time, so the two runs didn't have the same cards. Expect your numbers to be a bit different.

## Checks on version 2.1

These ran on a virtual phone with Android 15, using the same file you download.

| Check | Result |
|---|---|
| Google's sample ad is blocked, and shows again when blocking is off | ✅ |
| Normal internet keeps working with blocking on | ✅ |
| The bigger list downloads (103,867 domains) and everyday sites still open | ✅ |
| Blocking comes back by itself after a restart and after an app update | ✅ |
| The Quick Settings button turns it on and off | ✅ |
| Crashes | None |

The 25 small code checks for domain matching and lookups pass too.

## The ad skipper

- **Spotting ads:** I ran its rules over 115 cards saved from the real Inshorts. Three had been saved without their content, so they couldn't be judged. It got the other **112 right**, with no real story mistaken for an ad.
- **Swiping:** I tested this on a fake feed built to look like Inshorts to the skipper. It passed each ad on the first try, and when I swiped back to an ad on purpose, it left me there.

## Not tested yet

- Version 2.1 on a real phone. The Inshorts count used version 1.0.
- The ad skipper inside the real Inshorts app.
- **YouTube, at all.** The names of its Skip button may have changed, so this might need a fix.
- Any other app, including games.
- The bigger list over several days. If it breaks an app, switch that app off in the Apps tab.
- Battery use.
