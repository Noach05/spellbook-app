# Sharing homebrew: options and considerations

Written before any sharing code exists, as input for a research document. Status: **decided and built in v0.17**: option B, sent as text, file and QR code. The written-out version is "Design Considerations Sharing Homebrew in the D&D Companion App.docx" in this folder.

How to read the claims: **MEASURED** = measured for this document with the app's own records (how: see section 8). **SOURCED** = from the pages in section 9. **JUDGEMENT** = the author's reasoning. **VERIFY** = from general knowledge, check before quoting.

## 1. The question
Homebrew (spells, items, feats, backgrounds, species, classes, subclasses) is saved on one device. A player wants to give it to somebody else, "easily, through a serialized string" (the user's requirement). What should that string be, and how does it travel?

Situations to support:
- Sending one item or spell to a friend in a chat app.
- A DM handing a whole set (a subclass with its own spells) to the group.
- Two people at the same table, maybe without internet.
- Moving your own homebrew to a new phone.

## 2. Requirements
1. Works without an account or a server: the Android app can run fully on the device.
2. Survives copy and paste through chat apps, which may wrap lines, add spaces or change quotes.
3. Brings along what it depends on: a subclass is useless without its homebrew spells.
4. Still opens in later versions of the app, or says clearly that the app must be updated.
5. Safe to open when it comes from a stranger.
6. Contains only the homebrew: no character, no names, and nothing copied from the private rules pack.

## 3. How big is homebrew? (MEASURED)
Length in characters of the finished string. "Plain" is minified JSON; the others are compressed and then written as Base64.

| Sample | Plain JSON | JSON as Base64 | Deflate | Deflate + shared dictionary | Brotli |
|---|---|---|---|---|---|
| Item (Ring of Protection) | 286 | 382 | 267 | 96 | 240 |
| Spell (Fireball) | 746 | 995 | 627 | 272 | 551 |
| Feat (War Caster) | 778 | 1,038 | 603 | 299 | 492 |
| Species (Elf) | 1,532 | 2,043 | 956 | 762 | 852 |
| Subclass (Evoker) | 1,336 | 1,782 | 884 | 676 | 755 |
| Subclass + 10 spells | 8,042 | 10,723 | 3,403 | 2,764 | 2,876 |
| Class (Cleric, with its 20 levels) | 4,483 | 5,978 | 2,468 | 2,095 | 2,072 |
| Class + 40 spells | 36,137 | 48,183 | 13,054 | 12,230 | 11,064 |

What it has to fit in:

| Channel | Room | Basis |
|---|---|---|
| Discord message | 2,000 characters, 4,000 with Nitro | SOURCED, Discord support |
| WhatsApp message | 65,536 characters for a personal message | One unofficial source; the official limit was not found. VERIFY |
| QR code, largest size | 2,953 bytes, or 4,296 letters and digits, at the lowest error correction | SOURCED |
| Android clipboard / share | About 1 MB for everything an app is passing at once | SOURCED, no official page found. VERIFY |

Findings:
- Every single record except a full class fits in one ordinary Discord message when compressed with Deflate.
- Sets do not. A subclass with ten spells is over 3,000 characters. **A string alone cannot cover every case on every channel.**
- Compression gains little on one item (286 to 267), because Base64 adds a third. It gains most on sets.

## 4. Options for the string

### A. Plain JSON text
- For: readable, can be fixed by hand, no tools needed.
- Against: long; quotes may be changed into curly ones by keyboards and chat apps, which breaks it (VERIFY per app); invites half-copied pastes.

### B. JSON, Deflate, Base64url, with a version prefix
Looks like `SPELLBOOK1:eJyrVkrLz1ey...`.
- For: compact; only letters, digits, `-` and `_`, so nothing for a chat app to change; Deflate is built into Java and Android, so no extra library; browsers can also read it, which keeps the PWA possible (VERIFY browser support); the prefix makes it recognisable and gives a version number.
- Against: not readable; one lost character breaks all of it, so it needs a checksum to give a clear error.

### C. The same with a shared dictionary
- For: 20 to 65 % shorter for small things.
- Against: the dictionary becomes part of the format forever. Every version of the app, and every other reader, needs exactly the same one. Dictionary text must be SRD-safe because it ships in the app. Saves nothing where length hurts: 6 % on the largest sample.

### D. Brotli instead of Deflate
- For: about 10 to 20 % shorter.
- Against: needs an extra library on Android (VERIFY). Rarely changes whether something fits.

### E. A compact binary format (CBOR, Protocol Buffers)
- For: smaller before compression.
- Against: homebrew is mostly rules text, which a binary format does not shrink; a schema in two places; harder to debug. Not measured.

### F. A short code or link to a server
The string is only `ABCD-1234`, and the content is on a server.
- For: always short; the author can update it later; could grow into a browsable library.
- Against: needs hosting, upkeep, moderation and a privacy policy; does not work offline; links die when the server stops. Stored content makes the operator responsible for copyright complaints. Conflicts with requirement 1.

## 5. Options for how it travels
| Way | For | Against |
|---|---|---|
| Copy and paste | Works everywhere, asked for | Length limits; selecting a long text is fiddly |
| Android share sheet | One tap to any chat app; same string | Receiver still has to copy and import |
| File (`.spellbook`) | No length limit; tap to open | A file instead of a string; some apps block unknown file types (VERIFY) |
| QR code | Offline, at the table, no chat needed | Needs a QR library and, to scan, the camera permission; big codes are hard to scan. The Deflate bytes of one item, spell, feat, species, subclass or class all fit below 2,953 bytes (MEASURED: 200 to 1,851), but codes near the limit are dense |
| App link (`spellbook://...`) | One tap to import | Many chat apps don't make unknown link types tappable (VERIFY); long links get cut |

## 6. Considerations that matter whichever option is chosen
- **Versions.** The format number is separate from the app version. An older app that meets a newer number says "update the app" and imports nothing.
- **Identity.** Two people can both make "Flame Sword". Each record needs its own random id, kept when shared, so that importing it again is an update and not a second copy. Names alone are not enough.
- **Conflicts.** If you already have it: replace, keep both or skip. Never overwrite silently, because you may have edited yours.
- **Dependencies.** Follow the references (subclass to spells, background to feat and items) and pack homebrew ones. References to official content travel as a name only. If the receiver lacks that book, say so; the app already has such a warning.
- **Copyright.** Never pack the text of official records, also not when homebrew is based on one. A user can still type in book text; that cannot be detected, so a one-line reminder when sharing is the reasonable limit.
- **Safety.** Treat a string as hostile input: limit the length, limit the unpacked size while unpacking (a small string can unpack into gigabytes), limit counts and text lengths, accept only known fields and clamp numbers. Content is data and text; never code, links or pictures to load. Show what is inside before importing.
- **Balance.** The app cannot judge whether homebrew is fair. Show the effects in the preview, so a DM can.
- **Damage in transit.** Ignore spaces and line breaks when reading, find the string inside a longer message, and use a checksum so a half-copied string gives "this code is incomplete".
- **Deleting.** Characters may still use a homebrew item that its owner deletes. Deleting should warn and name those characters.
- **Privacy.** No author name unless it is typed in. No device or account information.

## 7. Recommendation (JUDGEMENT)
Option **B**, sent by **copy, paste and the Android share sheet**, with the **same content as a file** when it is too long for a chat message.

Why: it is the only option that meets all six requirements without hosting or extra libraries. C and D save characters in cases that already fit. F is the only one that makes large sets short, at a cost that does not suit a personal project; it can be added later on top of B, because the server would store the same string. QR is a good later addition for use at the table and needs no change to the format.

How the options score (2 good, 1 partly, 0 poor):

| | Offline | Survives chat | Small items | Large sets | Upkeep | No extra library | Total |
|---|---|---|---|---|---|---|---|
| A. Plain JSON | 2 | 0 | 1 | 0 | 2 | 2 | 7 |
| **B. Deflate + Base64url** | 2 | 2 | 2 | 1 | 2 | 2 | **11** |
| C. With dictionary | 2 | 2 | 2 | 1 | 0 | 2 | 9 |
| D. Brotli | 2 | 2 | 2 | 1 | 2 | 0 | 9 |
| E. Binary format | 2 | 2 | 1 | 1 | 1 | 1 | 8 |
| F. Server code | 0 | 2 | 2 | 2 | 0 | 1 | 7 |

The scores are unweighted judgement. A researcher should set weights with users.

What would change the recommendation: if most sharing turns out to be whole classes, or if people want to browse each other's work, F becomes worth its cost.

## 8. Method and limits
- Samples are existing SRD records and one feat, minified. Real homebrew may have longer text. Compressed with Node's zlib at level 9 and Brotli at its default; Base64 length counted as bytes times 4/3, without prefix and checksum (about 20 characters more).
- The dictionary was about 32 KB of other records. The samples were taken out of it, because leaving them in would make the result look better than it is.
- Not tested: real chat apps, QR scanning, or users.

## 9. Open questions and sources
To research: what players share now and where; whether chat apps change Base64 text; how people react to a long unreadable string compared with a file; QR size that still scans well from a phone screen; how other tools share homebrew.

Sources (read as search results on 2026-12-16, open them before quoting):
- Discord limits: https://support.discord.com/hc/en-us/articles/33694251638295-Discord-Account-Caps-Server-Caps-and-More
- QR capacity: https://www.thonky.com/qr-code-tutorial/data-encoding and https://www.keyence.com/ss/products/auto_id/codereader/basic_2d/qr.jsp
- WhatsApp length (unofficial): https://lettercounter.org/blog/whatsapp-character-limit-guide/
- Android 1 MB limit (unofficial): https://xckevin.github.io/en/blog/android-large-ipc-asharedmemory/
