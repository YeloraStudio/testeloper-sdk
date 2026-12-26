# Testeloper Demo: Privacy

English | [Turkish](PRIVACY.tr.md)

Testeloper Demo is a sample app for testing the Testeloper SDK. Testeloper is a service where Android developers have their
app tried by testers in a Google Play closed test. The demo app has no accounts and does not ask for your name, e-mail
address or other personal details. What the SDK sends to Testeloper depends on whether the app is paired with a tester.

**Before pairing, on every install**

- **The app opens.** About two seconds after the first screen appears, the SDK sends the app's package name, the SDK version,
  the app's version code and an attestation. This tells Testeloper that the build contains the SDK and opens. It is sent once
  per app and SDK version; if it does not get through, a later start tries again.
- **The app crashes at start.** If the app crashes before its first screen has stayed up for about two seconds, the SDK sends the
  same information plus an install ID and the crash's exception type, message and stack trace. An app that crashes this early
  cannot be paired, so the developer would not hear of it otherwise. It is sent once per app version, right away or on a later
  start. Phones that cannot create an attestation do not send it.

The attestation is a certificate chain made by Android. It shows which app this is, which certificate signed it and the security
state of the phone, so that Testeloper can check that the report comes from the real app. Phones below Android 7 cannot create
one and send the first report without it. The install ID is a random value the SDK creates on this install.

Nothing about how you use the app before pairing is sent, not even after you pair. While the app is running, the SDK keeps the
times of the latest session and the number of screens opened in memory only. When you pair, these are dropped and counting starts
from that moment.

**When you pair**

If you take part in a Testeloper closed test and pair the app from the Testeloper tester app, the SDK sends the pairing code, the
package name, the install ID, the SDK version and an attestation.

**After pairing, to measure that test**

- Sessions: start and end times, how long the app was in front, the number of different screens opened, and the number of
  touches. Where on the screen or on what you touched is not read.
- Crashes and errors the app reports: time, exception type, message, stack trace, the phone's available memory and whether it was
  low, whether the app was in front, the time since the app started, the app version, the thread's name, and the last steps before
  it: when the app was started, opened or left, the names of the app screens opened, the number of touches, low memory and earlier
  errors. The steps are kept on the phone and sent only with a crash, an error or a bug report.
- On Android 11 and later, when and why Android closed the app, with Android's description.
- When the app was first installed and last updated, its version code and the SDK version.
- Whether Google Play offers your phone a newer version of the app, and that version's code. The SDK asks Google Play for this;
  what Google handles is described at https://developer.android.com/guide/playcore/in-app-updates.
- Bug reports, only when you send one (shake the phone or press "Report a bug"): the text you write, the time, the app and SDK
  versions, the phone's available memory, the time since the app started, the last steps listed above and, only if you tick the
  box, a picture of the app's screen. The developer of the app sees the report. A picture you do not send is deleted when the
  report screen closes. Without a connection up to 5 reports wait on the phone. While the app is in front, the SDK reads the
  phone's motion sensor to notice the shaking; nothing it measures is stored or sent.

Contact: https://github.com/YeloraStudio/testeloper-sdk/issues
