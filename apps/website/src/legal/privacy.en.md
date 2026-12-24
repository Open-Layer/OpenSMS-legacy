OpenSMS has no accounts, no ads and no analytics, and the project has no server that receives your data. Grupo EFE, S.A. never sees your messages, your contacts or your phone number.

Your data leaves the phone only when you send a message, or when you decide to connect your own systems.

## What OpenSMS uses

| Data | What for |
|---|---|
| Your SMS | To receive, show, search and send them, because OpenSMS is your messaging app. |
| Your contacts | To show names instead of numbers, and to choose who to write to. It is optional. |
| The SIM cards and their status | To choose which one sends each message, and to know if it can send. |
| Notifications | To tell you that a message arrived. It is optional. |
| The network | Only for the API, its webhooks and Firebase, if you turn them on. |

OpenSMS does not use your location, your files, your camera or your microphone.

## What stays on the phone

| Data | For how long |
|---|---|
| Your messages, in the message store of Android | Until you delete them. They stay there if you change to another app or uninstall OpenSMS. |
| What your systems sent through the API: the numbers, the text, the result, and the address of each system | 30 days. You can choose from 1 to 365. |
| The result of the messages that you write on the phone, without the number or the text | The same. |
| The security log: changes in the API and its keys, and blocked addresses | The same. |
| The log of the notices that your systems received, without numbers or texts | 7 days. |

What has not finished yet stays until it finishes. If you delete a message, OpenSMS also deletes its number and its text from the data of the API.

OpenSMS keeps this data in its private storage, which Android encrypts. It keeps only a hash of the API keys, and encrypts the secrets of the webhooks with a key that Android protects. The backups of Android do not include any of it. Uninstalling the app deletes it.

Other apps that you allow to read your SMS can also read the messages of the message store.

## When your data leaves the phone

**When you send a message.** Your carrier and the carrier of the other person receive the number and the text. SMS are not end-to-end encrypted.

**If you turn on the API.** It is off by default. The systems that have a key can send messages, and read the ones that were sent through the API. They can read all the SMS of the phone only if you also allow it, with another option.

The API works in your local network and does not encrypt what it sends. Someone else on the same network could read it. Use it only on a network that you trust, or through a VPN.

**If you turn on Firebase.** It is off by default. Your systems can send the requests through the internet, with a Firebase project of your own. Google takes them to the phone, and can read the phone numbers, the texts and the API key. It also receives an identifier of this installation of the app. When you turn it off, the phone stops receiving them.

**If you add a webhook.** OpenSMS sends to that address the phone number and the status of the messages of the API, and the reference that your system wrote. It never sends the text.

You choose those systems and those addresses. What they do with the data depends on who manages them.

We do not sell your data or share it with anyone.

## What you can do

- Remove the permission of the contacts or of the notifications, in the settings of Android.
- Turn off the API or Firebase, revoke the keys, and delete the webhooks.
- Choose for how many days OpenSMS keeps the activity of the API.
- Delete messages and conversations.
- Choose another messaging app, or uninstall OpenSMS.

We do not have a copy of your data, so there is nothing to ask us to delete.

## This website

It does not use cookies, analytics or forms. Cloudflare, which manages its address, and GitHub, which hosts it, can receive the IP address of each visitor, as happens with any website. GitHub [keeps it for security](https://docs.github.com/en/pages/getting-started-with-github-pages/what-is-github-pages). We do not receive it.

## Changes

If this policy changes, we will publish the new version here, with its date. The code of the project keeps all the previous ones.
