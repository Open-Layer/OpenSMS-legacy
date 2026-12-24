Tell us what you wanted to do, what happened, the model of your phone, and your versions of Android and OpenSMS.

**Do not send us your messages, phone numbers or API keys**, not even in a screenshot. We do not need them to help you.

You can also [report an error on GitHub](https://github.com/Open-Layer/OpenSMS/issues), where everyone can read it. If it is a security problem, do not publish it: follow [these steps](https://github.com/Open-Layer/OpenSMS/security/policy).

## I do not receive messages

- Open OpenSMS and check that it is the default messaging app. If it is not, the app tells you and lets you choose it.
- Turn on the notifications. Without them, the messages arrive, but OpenSMS cannot tell you.
- If you used RCS chats in another app, turn them off there. OpenSMS only receives SMS.
- Photos and group messages are MMS, and OpenSMS cannot receive them yet. They are lost while it is the default app. If you need them, use another messaging app for now.

## A message was not sent

- Open the conversation. Below the message, OpenSMS says why: for example, there was no signal or the SIM was not available.
- Check with your carrier that you have credit, and that your plan allows SMS to that number.

## My system cannot connect to the API

- Check that the API is on, and that the phone and your system are on the same network.
- Copy the address from the app again. The network can give the phone a different one.
- Try another network. Some Wi-Fi networks for guests do not let the devices see each other.
- If the answer is `401`, check the API key. After 10 wrong ones, the phone blocks that address for 15 minutes.

The [API guide](https://github.com/Open-Layer/OpenSMS/blob/main/docs/api-guide.md#errors) explains the other errors.

## The API stops by itself

Some phones stop the apps that you are not using. In the settings of the API, open the battery saver: OpenSMS explains there what to change on your phone.
