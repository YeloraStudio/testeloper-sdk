# Data safety form

English | [Turkish](DATA_SAFETY.tr.md)

SDK 0.6.0. [What Testeloper is](README.md).

The steps and sentences below cover the data the Testeloper SDK collects. Google leaves the final declaration to the developer:
the owner of the app is responsible for what the form says.

- [Data safety form](https://support.google.com/googleplay/android-developer/answer/10787469)
- [Privacy policy](https://support.google.com/googleplay/android-developer/answer/10144311): needed in Play Console and in the
  app. If your policy is in another language, translate the sentences below.
- [Data handled by Google's update library](https://developer.android.com/guide/playcore/in-app-updates): take it into account
  when you fill in the form.

## Form steps

1. Open your app in Play Console and, on the "App content" page, go into the "Data safety" form.
2. Answer "Yes" to the data collection question. As for encryption in transit, Testeloper's data is sent encrypted; if the rest of your app's data is too, answer "Yes".
3. Answer the deletion request question according to your app's own situation. The SDK gives you no way that would let you answer "Yes" to it.
4. Tick these types: App activity: "App interactions". App info and performance: "Crash logs" and "Diagnostics". Device or other IDs: "Device or other IDs".
5. For each type: choose "Collected", do not choose "Shared". It is not processed ephemerally. Its collection is required. Purpose: "Analytics". For the device ID, also "Fraud prevention, security, and compliance".
6. Do not change your ticks for the data your app collects itself.

At the detailed level: the boxes are the same, the privacy policy sentence changes. If the buttons you named record game moves, likes or dialog choices, also tick the "Other actions" type.

After the test: once you have removed the SDK and no build with the SDK is left on any track, update the form again.

## Privacy policy sentence: basic level

> The closed-test version of this app contains the Testeloper SDK. For people who join a Testeloper test and pair the app, the time they use the app and their session times, the number of screens they open, the number of touches, crash and error records, the last steps before an error (when the app was started, opened or left, the names of the app screens opened, the number of touches, low memory, lost connection and earlier errors), the phone's memory state, the reasons the app was closed, its version and update state are sent to Testeloper with a randomly generated install ID. The information that the app was opened, and the record of a crash before the first screen, are also sent without pairing. The data is used only to measure the test and to prevent abuse, and is transferred over an encrypted connection. Raw usage data is deleted 3 months after the test closes.

## To add at the detailed level

> It also records which pages were opened, in which order and for how long, and how many times named buttons were pressed; the steps before an error then also contain these pages and buttons. Text on the screen, text typed into the app and touch positions are not collected.

## Bug reports from testers

Only when you turn on `SHAKE_TO_REPORT` or call `Testeloper.reportBug()` ([README](README.md#bug-reports-from-testers-optional)).
If you use neither, nothing here applies: the form and the privacy policy stay as described above, and no screenshot is ever taken.

Add to the form steps above:

1. Tick one more type under App activity: "Other user-generated content" (the text the tester writes).
2. For it: choose "Collected", do not choose "Shared". It is not processed ephemerally. Users can choose whether this data is
   collected. Purpose: "App functionality" and "Analytics". It is encrypted in transit.
3. The picture of the app's screen belongs to "App interactions", which Google defines as including "screenshots taken". You have
   ticked that type already. The picture is optional: it is sent only when the tester ticks the box for it.

The SDK never makes screen recordings, so do not tick "Videos" for it.

Add to the privacy policy:

> Testers who paired the app can send a bug report from inside it. The report contains the text they write, the app version, the phone's memory state, the last steps in the app and, only if they choose to attach it, a picture of the app's screen. It is sent to Testeloper over an encrypted connection and shown to the developer of the app. Sending a report is optional.
