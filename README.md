# 🌌 AstraLogin

**A user-friendly, efficient, and reliable login system designed for modern Minecraft servers.**

Created and maintained with 💻 from Poland by DawcoU 🇵🇱

AstraLogin is a modern, high-performance login plugin built specifically for newer Minecraft versions (1.18 - 26.4).
Developed in Java 17 and leveraging the Paper API for maximum efficiency, it is the perfect choice for Survival, RPG, and SMP servers. 🚀🎮

⭐ AstraLogin supports:

* Paper 📄
* Purpur 🟪
* Folia 🍃
* Arclight ⚡ (supported, but not recommended)
* Spigot 🚰 (supported, but not recommended)

⚠️ Spigot is supported, but it is not the recommended platform.
Some features may behave differently or cause compatibility issues.
Paper or its forks are strongly recommended for the best experience.

---

## 📸 Screenshots & Showcase

# 🔑 Login Screen

<p align="center">
  <img src="https://cdn.modrinth.com/data/cached_images/f53ab0ac8905f37fa35081639c1874b68b1713fc.png" alt="Login Screen" width="75%" />
</p>

<br>

# 💻 2FA Setup

<p align="center">
  <img src="https://cdn.modrinth.com/data/cached_images/b34aafae864de4b1c352d730df345a189cf2c6fd_0.webp" alt="2FA Setup" width="75%" />
</p>

<br>

# 🚫 Too Many Failed Logins

<p align="center">
  <img src="https://cdn.modrinth.com/data/cached_images/dab3c339698de86954d31ef37f7222f845e9cb20_0.webp" alt="Too Many Failed Logins" width="75%" />
</p>

<br>

# 🔧 Config

<p align="center">
  <img src="https://cdn.modrinth.com/data/cached_images/3f11a17e798e73510b568b6c17041876c0aa7e2c.png" alt="Config" width="75%" />
</p>

<br>

# 🤖🛡️ Captcha

<p align="center">
  <img src="https://cdn.modrinth.com/data/cached_images/5eb8702e42735cddcc6ee9f47d5e5be7c581ade0.png" alt="Captcha" width="75%" />
</p>

---

### 🚀 Key Features

- **Advanced Security:** Password hashing using the **BCrypt** or **Argon2id** algorithm, alongside encryption for sensitive data such as **TOTP secret keys** and **e-mail addresses**, ensuring no plain text is ever stored and protecting against dictionary attacks. Passwords are automatically re-hashed using the selected hashing algorithm after a successful login when necessary. 🛡️🔑🔐💻
* **Suspicious Activity Alerts:** Sends real-time notifications to administrators with permissions when suspicious actions occur, such as a player logging in from an unknown IP address completely different from their saved profile IP. 🚨🌐⚠️🛡️
* **Strict Input Validation:** Prevents players from registering with unauthorized characters, emojis, or special symbols. Includes a configurable regex pattern and pre-built rules to block weak passwords, such as those made entirely of letters or entirely of numbers. 🛑🔤🚫⚠️
* **Detailed Event Logging:** All key server events, including player logins, suspicious access attempts, and administrative actions, are logged to dedicated files in the `logs` folder inside the plugin directory. 📁📝📜🔍
* **Smart Brute-Force Protection:** 🚫🤖🔨
  * **Failed Attempts Limit:** Automatically kicks players after exceeding allowed login attempts. 🥾❌
  * **Margin of Error:** Configure extra "mercy" chances (margin) before a final action is taken. ⏳🛡️
  * **Temporary IP Bans:** If the limit is reached, the user's IP is banned to prevent further attacks without bloating your database. 🚫🛡️🌐🔒


* **Multi-Mode Captcha Protection:** Advanced defense mechanism against automated bot attacks and malicious scripts, featuring three distinct, highly customizable verification modes and three difficulty levels: **EASY, MEDIUM, and HARD**. Difficulty levels adjust the complexity of generated challenges, allowing server administrators to fine-tune the verification experience and security level. 🤖🧩🛡️
  * **Difficulty Levels:**
    * **EASY:** Simple challenges designed for quick and accessible verification.
    * **MEDIUM:** Moderately challenging puzzles requiring more attention and basic problem-solving.
    * **HARD:** More complex challenges designed to provide stronger protection against automated attempts.
  * **MAP Mode:** Generates and renders a custom map held in the player's hand displaying a distorted image containing a unique alphanumeric code which the player must type into the chat to verify. Requires PacketEvents to function properly as it directly dispatches custom map payload packets to the client. 🗺️🔤
  * **GUI Mode:** Presents an inventory puzzle filled with noise items where only specific choices are valid. Players must analyze the prompt question and click the correct item to pass. 🎒🖱️
  * **CHAT Mode:** The fastest verification mode requiring players to solve a dynamic mathematical riddle (e.g., `(2 + 6) * 5`) and type the correct numerical result directly into the chat. 🔢💬

* **Player Suspicion Levels:** Dynamic security tracking system featuring four tiers (**NONE**, **LOW**, **MEDIUM**, and **HIGH**) that increase or decrease based on suspicious and sensitive player behaviors. For players flagged with high suspicion, convenient features such as premium auto-login and automatic sessions are automatically restricted. 📈🔍🛡️



* **Two-Factor Authentication (2FA):** An additional layer of account security that protects player accounts with a verification code. AstraLogin supports three authentication methods. Players can choose and configure one method for their account. 🔐🛡️

  * **TOTP (Time-Based One-Time Password):** Players connect their account to an authenticator application (e.g., Google Authenticator). During verification, they must enter the current 6-digit code generated by the application. 📱
  * **Discord Authentication:** Players link their Minecraft account to Discord. During verification, the Discord bot sends a 6-digit verification code directly through a private message (DM). 🤖
  * **Mail Authentication:** Players configure an e-mail address for their account and receive verification codes directly in their inbox. This method requires administrator-configured SMTP settings. 📧

  **Player Setup:**

  Players can configure their preferred 2FA method using:

  * `/2fa setup totp` * Set up authenticator application verification.
  * `/2fa setup discord` * Set up Discord verification.
  * `/2fa setup mail` * Set up e-mail verification.

  For Mail Authentication, players must also configure their e-mail address using `/mail set <mail>`. They can remove it using `/mail del`.

  **Administrator Configuration:**

  #### Discord Two-Factor Authentication

  AstraLogin supports Discord-based two-factor authentication through a Discord bot.

  **Setup:**

  1. Create a Discord application in the [Discord Developer Portal](https://discord.com/developers/applications).
  2. Create a bot and copy its token.
  3. Enable the required `Message Content Intent` under Bot settings.
  4. Configure the bot token in AstraLogin's `config.yml`.
  5. Reload AstraLogin and verify that the bot connects successfully.

  Players can then link their Discord accounts using `/discord link`. They can disconnect them using `/discord unlink`.

  **Security:** Keep your bot token private. Never share it publicly.

  #### Mail Two-Factor Authentication

  Mail authentication requires an SMTP server to deliver verification codes.

  **Setup:**

  1. Open AstraLogin's `config.yml`.
  2. Locate the SMTP configuration section.
  3. Enter your SMTP server address and port.
  4. Configure your SMTP username and password.
  5. Set the sender e-mail address and other required mail settings.
  6. Reload AstraLogin and verify that the mail configuration works.

  **Security:** Keep your SMTP credentials private. Never share them publicly.


* **Account Management & Statistics:** Comprehensive tracking of player data, including registration/last login dates, 2FA status, UUIDs, and more! 📊🔍📈👤
* **Session System:** Allows players to rejoin without re-typing their password within a configurable time limit (IP-based). 🕒🔄💻
  * **Dedicated 2FA Sessions:** Separately manages 2FA verification, allowing players to authenticate their 2FA code periodically (e.g., once every 2 days) independently from the main login session. 📱🕒🔐⌛


* **In-Game Player Protection:** 🛡️🌍
  * **Equipment Protection:** Complete concealment of player inventory and armor during the login process to prevent exploits and unauthorized spying on other players' gear. 🎒🗡️🦺
  * **Location Protection:** Teleports unauthorized players to a secure location (or spawn) and restores their previous position only after successful login, preventing coordinate leaks and exploits. 📍🌍🗺️✨
  * **Inventory Storage:** Temporarily holds player items during the login process until they are authorized. 📦💾🔒


* **Visual Effects:** 🎨✨🎆
  * **Blindness Effect:** Keeps unauthorized players in total darkness. 🌑🕶️
  * **HEX Colors:** Full support for modern HEX color codes in the prefix and all messages via MiniMessage/Legacy! 🌈🎨🖌️
  * **Interactive Sound Effects:** Plays custom, configurable sound effects during various player actions (e.g., successful login, wrong password entry, invalid password format) to enhance the user experience. 🔊🎶✨


* **Seasonal Events:** 🎃🎄 Automatically activates themed events during configured dates, replacing standard sound effects with randomly selected seasonal sounds and displaying atmospheric messages.
* **Localization & Multilingual Support:** Native built-in language files with full translation support for **English**, **Polish**, **Spanish**, and **German**. 🌐🇵🇱🇬🇧🇪🇸🇩🇪
* **Admin Utilities:** 🛠️⚙️🧰
  * **Auto-Updater:** Configuration files automatically update when you install a newer plugin version. Additionally, you can automatically download the latest `.jar` file from Modrinth directly into the server's `update` folder via command, ensuring it installs seamlessly upon the next server restart. 🔄⚡
  * **Update Notifications:** Notifies administrators when a new version is available, with warnings about pre-release versions, newer versions, and available patches. 🛜🔔⚠️


* **Smart Schedulers:** Automatically selects the most suitable scheduler based on the server engine and available scheduling APIs, ensuring compatibility across supported platforms such as Paper, Folia, and other supported server implementations. ⚙️🧠🔄
* **AutoLogin Premium:** Automatic login system for premium accounts: 🌟👤💻
  * **FULL Mode:** Secure, complete Minecraft/Mojang session authentication handshake (requires ProtocolLib or PacketEvents depending on the selected backend configuration). 🔒✅
  * **MINI Mode:** Prototype mode that checks nickname existence in Mojang database without full authentication, allowing cracked logins with that nickname without a password. 🧪🔓


* **Password Recovery:** Using the PIN as a separate source of authentication confirmation, you can reset your password yourself. 🔑🔄📌🛡️
* **Security Reminders:** Periodically reminds players to boost their account security by enabling 2FA or setting up a recovery PIN. 🔔🛡️⏰📢

---

### 🛠️ Commands & Permissions

| Command                                                      | Description                                                                               | Permission                                                                                                                |
|--------------------------------------------------------------|-------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------|
| `/register <pass> <repeat>`                                  | Register a new account 🔐                                                                 | *None*                                                                                                                    |
| `/login <pass>`                                              | Log into the server 🔑                                                                    | *None*                                                                                                                    |
| `/logout`                                                    | Log out of the server ➡️                                                                  | *None*                                                                                                                    |
| `/pin setup`                                                 | Generates and privately displays a random recovery PIN when `security.pin.method: RANDOM` | *None*                                                                                                                    |
| `/pin setup <PIN>`                                           | Sets a manually entered recovery PIN when `security.pin.method: TYPING`                   | *None*                                                                                                                    |
| `/changepass <old> <new> <repeat>`                           | Change your current password 🔄                                                           | *None*                                                                                                                    |
| `/2fa setup <totp/mail/discord>`                             | Starts the configuration process for the selected 2FA method 🔐                           | *None*                                                                                                                    |
| `/2fa <unsetup/code>`                                        | Disable 2FA or verify the authentication code 📱                                          | *None*                                                                                                                    |
| `/mail set <mail>`                                           | Sets the player's mail address for mail 2FA 📧                                            | *None*                                                                                                                    |
| `/mail del`                                                  | Removes the player's configured mail address 📧                                           | *None*                                                                                                                    |
| `/discord link`                                              | Generates a pairing code to connect your Discord account 🔗                               | *None*                                                                                                                    |
| `/discord unlink`                                            | Disconnects a Minecraft account from a Discord account ⛓️‍💥                                 | *None*                                                                                                                    |
| `/forgotpass <PIN>`                                          | Resets password using pin 🔑🔄                                                            | *None*                                                                                                                    |
| `/unlinkdiscord <player>`                                    | Admin command to unlink a player's Discord account; blocked while Discord 2FA is active   | `astralogin.unlinkdiscord`                                                                                                |
| `/account <player>`                                          | View advanced account stats (UUID, IP, 2FA, dates) 📊                                     | `astralogin.account`                                                                                                      |
| `/accountslist`                                              | View all AstraLogin accounts 👥                                                           | `astralogin.accountslist`                                                                                                 |
| `/resetpass <player>`                                        | Deletes a player's password ❌                                                            | `astralogin.resetpassword`                                                                                                |
| `/resetip <player>`                                          | Resets the player's IP address 🌐                                                         | `astralogin.resetip`                                                                                                      |
| `/resetpin <player>`                                         | Resets the player's PIN 🔑❌                                                              | `astralogin.resetpin`                                                                                                     |
| `/resetmail <player>`                                        | Removes a player's configured mail address 📧❌                                           | `astralogin.resetmail`                                                                                                    |
| `/reset2fa <player>`                                         | Resets a player's 2FA 🔐                                                                  | `astralogin.reset2fa`                                                                                                     |
| `/resetaccount <player>`                                     | **Wipes all player data** (password, IP, location, 2FA eg.) ⚠️                            | `astralogin.resetaccount`                                                                                                 |
| `/moveaccount <old player> <new player>`                     | Transfers all AstraLogin player data to another account ▶️                                 | `astralogin.moveaccount`                                                                                                  |
| `/loginspawn <setspawn/delspawn> <before_login/after_login>` | Sets and removes the selected login spawn 🗺️                                              | `astralogin.spawn.set`, `astralogin.spawn.delete`                                                                         |
| `/astralogin reload`                                         | Reloads the plugin configuration ⚙️                                                       | `astralogin.reload`                                                                                                       |
| `/astralogin update`                                         | Downloads the latest version from Modrinth to the server's `update` folder 📥             | `astralogin.update`                                                                                                       |
| `/iptrust <info/set/reset> <IP> <score>`                     | Shows IP reputation, resets, and sets 📈📉                                                | `astralogin.iptrust.info`, `astralogin.iptrust.set`, `astralogin.iptrust.reset`                                           |
| `/iplist`                                                    | Shows all IP bans 🌐🛡️                                                                    | `astralogin.iplist`                                                                                                       |
| `/ipmanager <info/unban/bypass/unbypass> <player>`           | Manage IP bans and bypass status for players 🌐🛡️                                         | `astralogin.ipmanager.info`, `astralogin.ipmanager.unban`, `astralogin.ipmanager.bypass`, `astralogin.ipmanager.unbypass` |

**PIN configuration:** `security.pin.method` selects `RANDOM` or `TYPING`. `security.pin.length` sets the required PIN length (4–9 digits). In `RANDOM` mode, run `/pin setup`; AstraLogin generates the PIN and displays it only to the player. In `TYPING` mode, run `/pin setup <PIN>` and provide exactly the configured number of digits. The PIN is stored as a password hash and can be used with `/forgotpass <PIN>` for password recovery. A PIN can only be registered once; an administrator can clear it with `/resetpin <player>`.

**Other Permissions:**

* `astralogin.update` – Receive a notification when a new version is available and access plugin auto-updates. 📡🔔
* `astralogin.alerts` – Sends alerts about suspicious player activity 🔔👁️

---

### 📥 Installation

1. Download the `.jar` file from [Modrinth](https://modrinth.com/plugin/astralogin). 📥
2. Drop it into your `plugins` folder. 📂
3. Restart your server. 🔄
4. Customize your messages in the languages folder and settings in `config.yml`. 📝⚙️

---

### 🛠️ Other Projects

* 🛡️ **[AstraRedstoneSystems](https://modrinth.com/plugin/astraredstonesystems)** Check out my other plugin! It's an advanced redstone mechanics system with number gates and more!

---

# Links 💾

**GitHub AstraLogin:** [GitHub](https://github.com/DawcoU/AstraLogin) 🖥️

---

### 🌐 Support & Community

If you need help, want to report a bug, or follow the development by **DawcoU**, join our official Discord community:

🔗 **[Join our Discord Server](https://discord.gg/XcmcPMJZMT)** 💬👥

---

### 📦 AstraLogin API & Events (JitPack)

You can easily use AstraLogin as a dependency in your own projects using JitPack.

> ⚠️ **Note:** The API and Custom Events are available starting from **v4.6.0** and newer. Versions below `v4.6.0` do not support the API.
> Replace `Tag` in the examples below with a specific version tag from [AstraLogin GitHub Releases / Tags](https://github.com/DawcoU/AstraLogin/tags) (e.g., `v4.6.0`).

> ⚖️ **API Licensing Exception:** The API interfaces and classes are **exempt** from the main project's strict ARR (All Rights Reserved) license. You are fully authorized and legally safe to develop companion plugins, extensions, or helper tools (such as small utilities checking login status or 2FA) that hook into AstraLogin's API without violating terms! 🔓✨

#### Gradle (`build.gradle`)

```gradle
repositories {
    mavenCentral()
    maven { url = 'https://jitpack.io' }
}

dependencies {
    compileOnly 'com.github.DawcoU:AstraLogin:Tag'
}

```

#### Maven (`pom.xml`)

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>com.github.DawcoU</groupId>
        <artifactId>AstraLogin</artifactId>
        <version>Tag</version>
        <scope>provided</scope>
    </dependency>
</dependencies>

```

---

### 💻 Example 1: Basic API Access

```java
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;
import pl.dawcou.astralogin.api.AstraLoginAPI;
import java.util.UUID;

public class ExamplePlugin {

    private AstraLoginAPI api;

    public void loadApi() {
        RegisteredServiceProvider<AstraLoginAPI> provider = 
                Bukkit.getServicesManager().getRegistration(AstraLoginAPI.class);

        if (provider != null) {
            this.api = provider.getProvider();
        }
    }

    public boolean isPlayerAuthenticated(UUID uuid) {
        return api != null && api.isLogged(uuid);
    }
}

```

---

### 🔔 Example 2: Listening to AstraLogin Events

```java
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import pl.dawcou.astralogin.api.events.PlayerLoginEvent;

public class CustomLoginListener implements Listener {

    @EventHandler
    public void onPlayerLogin(PlayerLoginEvent event) {
        // Retrieve parameters provided by AstraLoginEvent
        Player player = event.getPlayer();
        String ip = event.getIp();
        long timestamp = event.getTimestamp();

        // Perform custom action on successful login
        player.sendMessage("Welcome back! Successfully logged in from IP: " + ip);

        // Example: Check or cancel event status if needed (since PlayerLoginEvent implements Cancellable)
        if (event.isCancelled()) {
            return;
        }
    }
}

```
