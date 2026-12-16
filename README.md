# TringTring

Android-wekker (Kotlin + Jetpack Compose, Android 9+).

## Functies
- Meerdere wekkers, aan/uit per wekker, zoeken op naam of tijd (`7`, `730`, `7:30`, `19:`).
- Geen dubbele wekkers: een wekker op dezelfde tijd en dag overschrijft de bestaande (na bevestiging).
- Globale standaardinstellingen; per wekker kan elk veld worden overschreven of teruggezet naar standaard.
- Geluid: 8 zelfgemaakte geluiden (`tools/generate_sounds.py`), eigen mp3/audiobestanden of een YouTube-link
  (valt na 15–20 s zonder geluid terug op een ingebouwd geluid).
- Volume loopt langzaam op tot het ingestelde volume (instelbare fade-in).
- Snooze met instelbare duur en maximum aantal keer.
- Wake-up check: na een gekozen wachttijd komt een schermvullende "Ben je echt wakker?"-melding; zonder
  "Wakker!" binnen 2 minuten gaat de wekker opnieuw af.
- Schermvullend wekkerscherm met eigen afbeelding of een van 8 ingebouwde SVG-achtergronden (`design/backgrounds`)
  en zelf te kiezen info: tijd, datum, weer (Open-Meteo), agenda, horoscoop (offline, op basis van geboortedatum), slaap.
- Home Assistant: gekozen lampen faden na een instelbare vertraging langzaam op tot de ingestelde felheid.
- Wekker uit Discord: elke avond na 20:00 leest de app het "Treinreis Morgen"-bericht van de bot (kanaal instelbaar)
  en zet een eenmalige wekker op de tijd van de gekozen naam (standaard Stijn). Staat er "vakantie" als les, dan
  komt er geen wekker. Lukt ophalen niet, dan wordt het tot 22:00 opnieuw geprobeerd en volgt een duidelijke melding
  "Wekker NIET ingesteld"; een gezette wekker geeft ook een melding. Nodig: bot-token met leesrechten in het kanaal
  en "Message Content Intent" aan.
- Slaap-tab: laatste echte telefoongebruik en echt wakker worden (via Gebruikstoegang), grafiek en geschiedenis;
  synchronisatie naar Health Connect (Samsung Health leest Health Connect als je dat in Samsung Health aanzet).

## Tips na installatie
Geef in Instellingen > Machtigingen: meldingen, volledig scherm, weergeven over andere apps (wekker echt
schermvullend tijdens gebruik), batterijoptimalisatie uit, gebruikstoegang (slaap), agenda en locatie.

## Bouwen
```
./gradlew assembleRelease
```
Zonder `release/tringtring-release.keystore` wordt met de debug-sleutel ondertekend.

## Structuur
- `data/` modellen, opslag, regels (duplicaten, volgende wekker)
- `alarm/` wekker-engine: AlarmManager, service, snooze, wake-up check, notificaties
- `ui/ringing/`, `info/` wekkerscherm, YouTube-speler, weer/agenda/horoscoop
- `ui/` lijst, editor, instellingen, intro, thema, logo
- `ha/` Home Assistant client en lamp-fade service
- `discord/` Discord-client, parser voor het treinbericht, avondplanning en meldingen
- `sleep/` slaapberekening, opslag, Health Connect, slaap-tab
