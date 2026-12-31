# Third-party files

`app/src/main/res/font/sans.ttf` is made from the variable font
[Google Sans Flex](https://github.com/googlefonts/googlesans-flex) (SIL Open Font License 1.1, see
`GoogleSansFlex-OFL.txt`). It is cut down with [fonttools](https://github.com/fonttools/fonttools) to what Litephone
uses: ends fully rounded, no slant, normal width, weights from 300 to 800, and the characters of languages written in
Latin letters. Android shows all others in its own font. Google has nothing to do with Litephone.

`app/src/main/res/raw/zones.txt` says roughly where each time zone is. It is made from release 2026f of the
[IANA time zone database](https://www.iana.org/time-zones), which is in the public domain: the coordinates in
`zone.tab`, rounded to a tenth of a degree, and the older names of the zones in `tzdata.zi`.
