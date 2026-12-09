# Game Deals iOS TestFlight trial

This is the per-app source of truth for the external TestFlight trial. The public App Store submission is separate. Do not submit a beta build for review or publish the invitation link until Bam approves the trial release.

## App and build

- App: Game Deals and Giveaways (`pm.bam.gamedeals.ios`)
- Candidate: 1.6.0 (10600), uploaded 10 November 2026 and processed by Apple
- App minimum iOS: 15.0; TestFlight testers need iOS 16 or later
- Language: English
- Feedback: support@bam.pm and TestFlight feedback
- Privacy policy: https://bam.pm/privacy_policy.txt
- Support: https://gamedeals.bam.pm/
- External group: Game Deals trial
- Public link: https://testflight.apple.com/join/m4ZKHYMD (created, not yet published)

## Readiness checked 14 November 2026

| Requirement | State |
|---|---|
| Existing App Store Connect app and internal tester group | Present |
| Signed iOS build 1.6.0 (10600) | Processed and valid; already staged in the external group |
| External group and public link | Active; no tester cap; invitation page recognizes Game Deals |
| English beta description, support address, privacy and support links | Saved in App Store Connect |
| What to Test for build 1.6.0 | Saved in App Store Connect |
| Reviewer contact and IsThereAnyDeal demo credentials | Saved in Apple's TestFlight review details from the gitignored local file |
| Beta review | Approved by Apple on 15 November 2026 |
| Support and privacy pages | Both return HTTP 200 |
| Winter Sale event | Off in the live event document |
| Crash reporting | Sentry has the 1.6.0 release; no iOS error signal has been observed yet |

The public App Store version 1.5.6 remains `WAITING_FOR_REVIEW` as of 15 November. This trial does not modify that submission. There is no need to make a new tag, so Android is untouched.

## Trial opening on 15 November 2026

The public TestFlight page recognizes Game Deals and invites users to open it in TestFlight. A physical iPhone installation has not been checked. The GitHub TestFlight directory issue, free Beta Family test, Departures and CodeWing listings, MacRumors thread and both Reddit posts are live. At the initial follow-up check, one external tester had joined and Sentry showed no iOS errors for this build in the preceding day. Bam paused further browser work on 15 November; the other drafted posts remain unpublished. Live links and follow-up states are in [recruiting.md](recruiting.md).

## TestFlight beta app description

Game Deals and Giveaways helps you compare PC game prices across stores, find free-to-keep giveaways and browse bundles. Check a game's price history, filter deals by store and region, and open a store page when you find an offer. The app is free, has no ads, and works without an account. If you already use IsThereAnyDeal, you can optionally sign in to sync your waitlist and collection and receive sale alerts. Please report anything that breaks or feels confusing through TestFlight feedback or support@bam.pm.

## What to Test for 1.6.0

Compare a game's prices across stores, change your region and filters, and open a store offer. Browse giveaways and bundles. Check the Free Games widget; if you use IsThereAnyDeal, sign in and try the waitlist, sale alerts and Waitlist Deals widget. This build gives deal cards a consistent look, including a red badge for discounts of 75% or more and markers for new, all-time and store-low prices. Please report broken prices or links, crashes and confusing screens through TestFlight feedback or support@bam.pm.

The Winter Sale guide in this build is controlled by a remote event switch and is currently off. Do not promise it as a trial task until it is enabled.

The iPhone-only directory, forum, Beta Family and Reddit drafts, plus the posting tracker, are in [recruiting.md](recruiting.md).

## Reviewer information

Use the existing, gitignored `store/ios/review/contact.local.json` for the contact and working IsThereAnyDeal demo account. The app works without signing in, but the demo account is needed to review waitlist, collection and alerts. Use `store/ios/review/notes.txt` for navigation notes; do not put credentials in the notes.

## Release gate

Bam approved sending the saved reviewer contact and demo credentials to Apple and submitting the iOS build. Both actions completed on 14 November 2026. Apple approved the beta review on 15 November; the public invitation page recognizes the app. The iPhone-only recruiting work can now proceed. Do not trigger another tag: the tag-based CI pipeline also uploads Android.

The scheduled review check runs `python3 store/ios/trial/check_review.py`. It reads the gitignored `asc.local.json` file, queries Apple, and prints only the build's review states. The local config holds the API key file path and resource IDs, not the private key itself.
