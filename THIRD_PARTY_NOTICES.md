# Third-party notices

## Mana Font 1.18.0

Magic: The Gathering symbol font by Andrew Gioia.
Source: https://github.com/andrewgioia/mana (tag `v1.18.0`), https://mana.andrewgioia.com

| What the app uses | File here | License |
|---|---|---|
| The font `fonts/mana.ttf`, unchanged (SHA-256 `a23809f7c0af7f9866734216bdd73bce2cfedd67333f5cde86a9ee066fa69819`) | `app/src/main/res/font/mana.ttf` | SIL Open Font License 1.1 — [`mana-font-OFL-1.1.txt`](app/src/main/assets/licenses/mana-font-OFL-1.1.txt) |
| Symbol names, their characters and colors taken from `css/mana.css` | `ManaFontGlyphs.kt` (generated), `ManaSymbolIcon.kt` | MIT License — [`mana-css-MIT.txt`](app/src/main/assets/licenses/mana-css-MIT.txt) |

The upstream repository has no license file of its own: the licenses above are the ones named in
its README. The license files are packaged into the app (`assets/licenses`).

## Magic: The Gathering symbols

All mana, tap and card type symbol images are copyright Wizards of the Coast
(https://magic.wizards.com). The licenses of the font and the CSS do not cover them.
This app is not produced by or endorsed by Wizards of the Coast.

## TOPdeck

The logo of topdeck.ru (https://topdeck.ru/icons/td-logo-crab.svg), converted to
`app/src/main/res/drawable/ic_topdeck_logo.xml`, marks the button that searches the prices
there. The logo belongs to its owners; this app is not affiliated with TOPdeck.

## Scryfall

Pictures of symbols that the font does not have are downloaded at run time from Scryfall
(`GET https://api.scryfall.com/symbology`, https://scryfall.com/docs/api/card-symbols) and kept
on the device. They are not part of the app package. The symbols in them belong to Wizards of
the Coast. Card pictures also come from Scryfall. This app is not affiliated with Scryfall.
Read Scryfall's rules on API and image use before publishing the app.
