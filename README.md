# Natomanija

Internetinė muzikinių kūrinių bibliotekos ir akordų transponavimo sistema. Kiekvienas naudotojas turi asmeninę erdvę, gali tvarkyti kūrinius ir suteikti kitiems registruotiems žmonėms skaitytojo prieigą.

**Debesijos versija:** [natomanija.onrender.com](https://natomanija.onrender.com). Prisijungus ta pačia paskyra iš skirtingų įrenginių naudojami tie patys debesijos duomenys. Vietinis paleidimas turi atskirą DB ir PDF saugyklą.

## Dokumentacija ir įrodymai

- [III etapo architektūros dokumentas – Word](docs/Natomanija-III-etapo-architektura.docx).
- [To paties dokumento PDF versija](docs/Natomanija-III-etapo-architektura.pdf).
- [Palaikomumo bandymas ir išsamūs pakartojimo žingsniai](docs/palaikomumo-bandymas.md).
- [Bandymo bazė, pakeitimų palyginimai ir faktiniai rezultatai](docs/palaikomumas/).
- [Pradinis I etapo projektas](Kursinis%201%20etapas.pdf).

## Galimybės

- Registracija vardu, el. paštu ir slaptažodžiu; instrumentas neprivalomas. Prisijungiama el. paštu.
- Asmeninė biblioteka: kūrinių pridėjimas, redagavimas, šalinimas ir paieška pagal pavadinimą / atlikėją.
- Bendrinimas su jau užsiregistravusiu naudotoju pagal el. paštą. Skaitytojo prieiga suteikiama iš karto, laiškai nesiunčiami.
- Akordų transponavimas pagal pustonių poslinkį, pradinę / tikslinę tonaciją arba išsaugotą kūrinį.
- „Pritaikyti man“: artimiausia tinkamos dermės tonacija pagal prisijungusio naudotojo asmeninius nustatymus.
- Erdvės pavadinimas, patogių tonacijų rinkinys ir rezultato rašyba diezais arba bemoliais.
- Vienas privatus PDF kūriniui: įkėlimas, pakeitimas, peržiūra, atsisiuntimas ir pašalinimas.
- Asmeninės mokymosi būsenos: „Planuoju mokytis“, „Mokausi“, „Išmokta“. Jos atskiros ir bendrinamiems kūriniams.

Kūriniui sukurti pakanka pavadinimo. PDF, atlikėją, pradinę tonaciją, akordus ir BPM galima pridėti vėliau. Transponavimui reikia tekstinės akordų sekos; PDF viduje esančios natos netransponuojamos. Originalas DB neperrašomas transponuojant.

## Technologijos

| Technologija | Paskirtis |
| --- | --- |
| Java 21, Maven | Programos kodas ir surinkimas |
| Spring Boot 4.0.9, Spring Web MVC | REST API, statinė sąsaja ir integruotas serveris |
| Spring Data JPA / Hibernate | Esybės, ryšiai ir PostgreSQL užklausos |
| Spring Security, JWT HS256, BCrypt | Autentifikavimas ir slaptažodžių maišos |
| PostgreSQL 17 | Vietinė DB oficialiame `postgres:17` konteineryje |
| HTML, CSS, JavaScript | Naršyklės sąsaja ir fetch užklausos |
| JUnit Jupiter, Spring Boot Test | Modulio, DB ir HTTP testai |
| Docker Compose | Vietinis programos ir DB paleidimas |
| Render, Supabase | Debesijos programa, PostgreSQL ir privatūs PDF |

Priklausomybės yra [pom.xml](Natomanija/pom.xml). Docker surinkimui naudojamas Maven su JDK 21, vykdymui – Temurin JRE 21. Sąsajai nereikia Node.js ar npm; Thymeleaf priklausomybė yra, tačiau puslapis pateikiamas iš statinių failų.

## Greitas vietinis paleidimas per Docker

Reikia Git, veikiančio Docker Desktop / Docker Engine su Compose ir interneto pirmam surinkimui. Java, Maven ir PostgreSQL atskirai kompiuteryje diegti nereikia. Windows aplinkoje naudoti Docker Desktop su Linux konteineriais; `docker version` turi parodyti **Client ir Server**.

### 1. Parsisiųsti projektą

```powershell
git clone https://github.com/sashames-boop/PROGRAM-SISTEM-PROJEKTAVIMAS.git
cd PROGRAM-SISTEM-PROJEKTAVIMAS
```

Jei jau klonuota, pasiimti norimą naujausią versiją su `git pull --ff-only`. Toliau komandas vykdyti repozitorijos šaknyje, kur yra `compose.yaml` ir `Dockerfile`, tame pačiame PowerShell lange.

### 2. Nustatyti vietinius prisijungimo parametrus

Naujai vietinei DB pasirinkti slaptažodį. Sugeneruoti 32 baitų Base64 JWT raktą:

```powershell
$natomanijaDbPassword = Read-Host 'Vietines PostgreSQL DB slaptazodis' -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $natomanijaDbPassword).Password

$natomanijaJwtBytes = New-Object byte[] 32
$natomanijaRandom = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$natomanijaRandom.GetBytes($natomanijaJwtBytes)
$natomanijaRandom.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($natomanijaJwtBytes)
```

DB slaptažodį ir JWT raktą išsisaugoti privačiai. `.env` kurti nebūtina. Compose skaito šio terminalo kintamuosius; jis neperskaito IntelliJ Main ar Maven Runner nustatymų. `DB_USER` ir DB vardas šiame variante jau nustatyti kaip `natomanija`.

Jei šiame kompiuteryje DB tomas jau yra, įvesti **jo tikrą esamą slaptažodį**. Pakeitus `DB_PASSWORD` kintamąjį, anksčiau sukurto PostgreSQL naudotojo slaptažodis savaime nepasikeičia.

### 3. Paleisti sistemą

```powershell
docker compose up -d --build
docker compose ps
```

Kai `app` ir `db` rodomi kaip **healthy**, atidaryti [http://localhost:8080](http://localhost:8080). Pirmas surinkimas parsisiunčia atvaizdus ir Maven priklausomybes; vėlesni naudojasi podėliu.

Compose sukuria DB / naudotoją `natomanija`, o Hibernate paruošia lenteles (`ddl-auto=update`). Naujoje DB **užsiregistruoti savo paskyrą**. Papildomai paleisti IntelliJ Main nereikia. Naujam vietiniam paleidimui Supabase raktų ir migracijos SQL nereikia.

### 4. Sustabdyti, paleisti vėl arba atnaujinti

```powershell
# Sustabdyti, išlaikant DB ir PDF
docker compose stop

# Vėl paleisti su nustatytais aplinkos kintamaisiais
docker compose up -d

# Po kodo atnaujinimo perkurti atvaizdą
docker compose up -d --build

# Peržiūrėti paskutines programos žurnalo eilutes
docker compose logs --tail 60 app
```

Atidarius naują terminalą `DB_PASSWORD` ir `JWT_SECRET` nustatyti vėl. Turimas reikšmes galima įvesti nespausdinant jų ekrane:

```powershell
$natomanijaDbPassword = Read-Host 'Esamas DB slaptazodis' -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $natomanijaDbPassword).Password
$natomanijaJwtKey = Read-Host 'Esamas JWT_SECRET' -AsSecureString
$env:JWT_SECRET = [System.Net.NetworkCredential]::new('', $natomanijaJwtKey).Password
docker compose up -d
```

Sugeneravus naują JWT raktą DB duomenys lieka, tačiau anksčiau išduoti žetonai nebegalioja – reikia prisijungti iš naujo.

### Prievadai ir duomenys

- Programa: `127.0.0.1:8080`. Jei užimta, prieš `up` nustatyti `$env:APP_PORT = '8081'` ir naudoti localhost:8081.
- DB: `127.0.0.1:5432`. Jei užimta, nustatyti `$env:DB_PORT = '5433'`. Programos konteineris ir toliau jungiasi per `db:5432`.
- `postgres_data` tome saugoma DB, `score_data` tome – PDF. `stop` ir įprastas `down` juos išlaiko. **`docker compose down -v` pašalina tomus ir jų duomenis**, todėl įprastam sustabdymui jo nenaudoti.
- Git perduoda kodą, ne vietinius DB / PDF tomus. Kitame kompiuteryje naujas vietinis paleidimas turi atskirus duomenis nuo debesijos ir kitų kompiuterių.

## Paleidimas per IntelliJ ir Maven

Šis variantas skirtas kodo kūrimui ir testams. Reikia JDK 21 ir Maven (tinka integruotas IntelliJ). Pagrindinis Docker variantas šių įrankių kompiuteryje nereikalauja.

1. Repozitorijos šaknyje, nustatę `DB_PASSWORD`, paleisti tik DB: `docker compose up -d db`. Jei Docker `app` jau veikia 8080 prievadu, jį sustabdyti su `docker compose stop app`.
2. IntelliJ atidaryti `Natomanija/pom.xml` kaip Maven projektą ir pasirinkti Java 21.
3. Main konfigūracijoje nustatyti `DB_USER=natomanija`, tikrą vietinės DB `DB_PASSWORD` ir Base64 `JWT_SECRET`. Darbinis katalogas – `Natomanija`.
4. Paleisti [org.example.Main](Natomanija/src/main/java/org/example/Main.java) ir atidaryti localhost:8080.

Numatytas JDBC adresas Main ir testams – `jdbc:postgresql://localhost:5432/natomanija`. Jei DB paskelbta kitu prievadu, atitinkamai nustatyti `SPRING_DATASOURCE_URL`, pvz., `jdbc:postgresql://localhost:5433/natomanija`.

Main ir Maven Runner aplinkos kintamieji nustatomi atskirai. Testams tuos pačius `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` įrašyti ir į Maven Runner. Maven Wrapper projekte nepridėtas; jei terminalas neatpažįsta `mvn`, naudoti IntelliJ Maven langą.

Main PDF katalogas pagal nutylėjimą yra `./data/scores` jo darbiniame kataloge, Docker – atskiras tomas `/app/data/scores`. Pereinant tarp šių variantų su ta pačia DB reikia perkelti ir jos naudojamus PDF arba naudoti vieną pasirinktą saugojimo vietą.

## Naudojimas ir transponavimo taisyklės

1. Užsiregistruoti ir prisijungti. Registracija automatiškai sukuria asmeninę erdvę su OWNER naryste.
2. Pridėti kūrinį; transponavimui įvesti originalią tonaciją ir tekstinius akordus.
3. Kūrinio kortelėje pasirinkti tikslinę tonaciją arba spausti „Pritaikyti man“. Rankinės formos yra šoniniame modulyje.
4. „Erdvės nustatymuose“ išsaugoti patogias tonacijas ir SHARPS / FLATS rašybą. Bendrinamam kūriniui naudojamos **skaitytojo asmeninės patogios tonacijos**, o rašyba – **kūrinio erdvės**.
5. Prireikus įkelti PDF, pažymėti savo mokymosi būseną ar suteikti kitam registruotam žmogui READER prieigą.

Akordai atskiriami tarpais. Palaikomi baziniai mažoriniai / minoriniai akordai (`C`, `Am`, `F#`, `Bbm`) ir viena bosinė nata po `/` (`C/G`, `Am/E`, `F#/C#`). Priimami `#`, `b` ir bemolio ženklas `♭` standartinėse Db, Eb, Gb, Ab, Bb rašybose. Tarpų vieno `/` akordo viduje nėra; `C/Gm`, `C//G`, `C/G/E` ir septakordai nepalaikomi.

| Įvestis | Veiksmas | Rezultatas SHARPS |
| --- | --- | --- |
| `C Am F G` | C → E | `E C#m A B` |
| `C Am F G` | C → A | `A F#m D E` |
| `C/G Am/E F/C G/D` | C → D | `D/A Bm/F# G/D A/E` |

Parenkama trumpiausia kryptis; vienodų ±6 atveju pasirenkama +6. Mažoro ir minoro tarpusavyje nekeičia. „Pritaikyti man“ renkasi artimiausią tos pačios dermės patogią tonaciją; vienodo atstumo atveju pirmenybė teigiamam poslinkiui. Rinkiniui esant tuščiam ar netinkamos dermės pateikiama klaida – tikslinė tonacija savavališkai neparenkama.

PDF riba – **10 MiB**. Failai privatūs, peržiūrimi per autentifikuotą programos API. Mokymosi būsena asmeninė net bendrinamam kūriniui. Serverio akordų sekos riba – 1000 simbolių; tonacijų laukuose leidžiama viena tonacija be `/`.

## Testai ir palaikomumo bandymas

Visam rinkiniui reikia veikiančios PostgreSQL DB ir Main / Maven konfigūracijos skyriuje nurodytų kintamųjų. Aplanke `Natomanija`:

```powershell
mvn verify
```

IntelliJ: Maven → Lifecycle → verify. Rezultatai rodomi Run lange ir `Natomanija/target/surefire-reports/`. Sėkmė – `BUILD SUCCESS`, `Failures: 0`, `Errors: 0`.

Paskutinėje [užfiksuotoje patikroje](docs/palaikomumas/rezultatai.json) praėjo **192 testai**, 0 failures / errors / skipped. Testai tikrina modulį, autentifikavimą, JWT, DB / narystes, HTTP teises, nustatymus, PDF ir asmeninę pažangą. Jie kuria savus testinius duomenis; ankstesnių demonstracinių paskyrų nereikia.

Tik naujo formato ir jo tonacijų ribų / integracijos testai:

```powershell
mvn "-Dtest=TranspositionKeyTest,TranspositionSlashTest,SlashChordIntegrationTest" test
```

Palaikomumo bandymas:

- Prieš formatą atskirtas tonacijos normalizavimas: Transposition ir dvi paslaugų kvietimo vietos. [Paruošimo palyginimas](docs/palaikomumas/paruosimas.patch).
- Užfiksuota [179 testų bazė](docs/palaikomumas/baze/testu-rezultatai.json). C/G → D/A testas toje bazėje [tikėtinai nesuveikė](docs/palaikomumas/pries-pakeitima.json).
- Nuo paruoštos bazės [naujam formatui pakeistas tik Transposition](docs/palaikomumas/formato-pakeitimas.patch). Visi 16 originalių testų failų liko nepakeisti; galutinis rinkinys – 192 testai.
- [Naršyklės patikra](docs/palaikomumas/narsykles-patikra.json) patvirtino esamų formų, bibliotekos ir FLATS veikimą. Testinės paskyros / kūriniai pašalinti, DB įrašų kiekiai prieš ir po sutapo.

Išsami bazės, nesėkmės ir galutinės sėkmės pakartojimo instrukcija yra [bandymo apraše](docs/palaikomumo-bandymas.md#kaip-pakartoti). Bazės kodą laikinai keisti tik atskiroje projekto kopijoje, kaip nurodyta ten.

## SaaS, API ir kodo vietos

Klientas yra **Workspace**, prieiga tikrinama pagal DB saugomą narystę. OWNER tvarko kūrinius, PDF, nustatymus ir narius. READER peržiūri bei transponuoja, bet negali jų keisti. Abi rolės valdo tik savo mokymosi pažangą.

API, išskyrus registracijos ir prisijungimo POST, reikia `Authorization: Bearer <JWT>`. Tapatybė imama iš patikrinto JWT `sub`; rolės ir narystės kiekvienai užklausai tikrinamos DB. JWT galioja 30 minučių, naršyklėje saugomas sessionStorage. API neturi ankstesnės užklausos naudotojo HttpSession būsenos.

Pavyzdys: `POST /api/workspaces/{w}/songs/{s}/transpose-preferred` be JSON kūno. Serveris pats skaito kūrinį, narystę, rašybą ir naudotojo patogias tonacijas. Kitas procesas galėtų aptarnauti tokią užklausą, jei turėtų tą pačią DB, JWT rakto ir bendros failų saugyklos konfigūraciją.

| Ką parodyti | Kodo vieta / įrodymas |
| --- | --- |
| Skaičiavimas ir `/` akordų patikra | [Transposition](Natomanija/src/main/java/org/example/transposition/Transposition.java), [modulio testai](Natomanija/src/test/java/org/example/transpose/TranspositionTest.java), [naujo formato testai](Natomanija/src/test/java/org/example/transpose/TranspositionSlashTest.java) |
| „Pritaikyti man“ nustatymų pritaikymas | [WorkspaceTranspositionService](Natomanija/src/main/java/org/example/workspace/WorkspaceTranspositionService.java) – preferredSong / nearestPreferredKey; [HTTP testas](Natomanija/src/test/java/org/example/workspace/WorkspaceLibraryApiTest.java#L830) |
| Erdvės izoliacija ir OWNER / READER | [WorkspaceAccess](Natomanija/src/main/java/org/example/workspace/WorkspaceAccess.java), [LibraryService](Natomanija/src/main/java/org/example/library/LibraryService.java), [teisių HTTP testai](Natomanija/src/test/java/org/example/workspace/WorkspaceLibraryApiTest.java#L436) |
| Skirtingas rezultatas pagal erdvės nustatymą | [OutputNotation](Natomanija/src/main/java/org/example/workspace/OutputNotation.java), [dviejų erdvių testas](Natomanija/src/test/java/org/example/workspace/WorkspaceLibraryApiTest.java#L607) |
| Stateless saugumo grandinė | [SecurityConfiguration](Natomanija/src/main/java/org/example/auth/SecurityConfiguration.java) – STATELESS ir NullRequestCache |
| PDF prieiga ir pakeičiama saugykla | [ScoreService](Natomanija/src/main/java/org/example/library/ScoreService.java), [ScoreStorage](Natomanija/src/main/java/org/example/library/ScoreStorage.java), [PDF testai](Natomanija/src/test/java/org/example/library/ScoreApiTest.java) |
| Asmeninė mokymosi pažanga | [LearningProgress](Natomanija/src/main/java/org/example/library/LearningProgress.java), [LibraryService](Natomanija/src/main/java/org/example/library/LibraryService.java) |
| Vietinis paleidimas ir aplinkos konfigūracija | [Dockerfile](Dockerfile), [compose.yaml](compose.yaml), [application.properties](Natomanija/src/main/resources/application.properties) |

## Debesijos diegimo pakartojimas

1. Supabase Free projekte paruošti PostgreSQL DB ir **privatų** `scores` bucket su `application/pdf`. Išjungti nereikalingą **Data API**, nes programos lenteles pasiekia Spring per JDBC.
2. Supabase **Connect → Direct → Session pooler** pasirinkti host, naudotoją ir 5432 prievadą. **Settings → API Keys → Secret keys** pasiimti serverio `sb_secret_...` raktą.
3. Render **New → Blueprint** prijungti repozitoriją ir jos šaknies [render.yaml](render.yaml). Konfigūracija numato vieną Free Docker web paslaugą Frankfurte; DB ir PDF yra Supabase.
4. Blueprint formoje įvesti šias reikšmes:

| Render kintamasis | Reikšmė |
| --- | --- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://<SESSION-POOLER-HOST>:5432/postgres?sslmode=require` |
| `DB_USER` | Tikslus pooler naudotojas, paprastai `postgres.<project-ref>` |
| `DB_PASSWORD` | Supabase projekto DB slaptažodis |
| `SUPABASE_URL` | Projekto `https://<project-ref>.supabase.co` adresas |
| `SUPABASE_SECRET_KEY` | Serverio `sb_secret_...` raktas |

`<...>` pakeisti savo projekto reikšmėmis. Naudotojo ir slaptažodžio į JDBC URL neįtraukti. `JWT_SECRET` Blueprint sugeneruoja kaip 256 bitų Base64 raktą. `SCORE_STORAGE_TYPE=supabase`, `SUPABASE_BUCKET=scores`, SQL žurnalo išjungimas, Hikari ryšių limitas ir kiti nustatymai jau yra konfigūracijoje. Programos prievadą pateikia Render per `PORT`.

Po sėkmingo diegimo atidaryti paslaugos viešą adresą ir išbandyti registraciją, kūrinį, transponavimą bei PDF. Po naujo commit / push pasirinkti **Manual Deploy → Deploy latest commit** – automatiniai diegimai išjungti. Tikrų DB slaptažodžių, JWT rakto ar Supabase Secret key į Git ir naršyklės kodą nekelti.

Veikimas debesijoje patvirtintas viešomis HTTP patikromis ir registracijos / kūrinio / PDF scenarijais bei prisijungimu iš kito kompiuterio. Išsamūs izoliavimo, nustatymų ir naujo formato testai užfiksuoti vietoje. Prieš demonstraciją atskirai patikrinti konkrečią naujausią Render versiją ir DB / PDF išlikimą po paslaugos perkrovimo; vien sėkmingas puslapio atsidarymas šios savybės neįrodo.

[Render Free](https://render.com/docs/free) po 15 min. be užklausų užmigdo web paslaugą; pirmas atidarymas gali užtrukti apie minutę. [Supabase Free](https://supabase.com/pricing) projektas po savaitės neaktyvumo gali būti pristabdytas. Prieš demonstraciją atidaryti ir patikrinti paslaugą iš anksto.

## Projekto struktūra ir ribojimai

```text
Dockerfile, compose.yaml, render.yaml   Surinkimas ir diegimas
Natomanija/pom.xml                     Maven projektas
Natomanija/src/main/java/org/example/
  auth/                               Registracija, prisijungimas ir JWT
  controller/                         REST valdikliai ir klaidų apdorojimas
  transposition/                      Nepriklausomas skaičiavimo modulis
  workspace/                          Erdvės, narystės ir nustatymai
  library/                            Kūriniai, PDF ir asmeninė pažanga
Natomanija/src/main/resources/static/  HTML, CSS ir JavaScript
Natomanija/src/test/java/              Automatiniai testai
docs/                                 Architektūros dokumentas ir bandymo įrodymai
```

[migrate-library-to-workspaces.sql](scripts/migrate-library-to-workspaces.sql) – vienkartinis senos PostgreSQL struktūros atnaujinimas nuo kūrinio `user_id` į `workspace_id`. Programa jo automatiškai nevykdo. Naujos tuščios DB paleidimui jo nereikia; esamai jau atnaujintai DB jo nekartoti. Jei atnaujinama sena DB, laikytis [atsarginių kopijų ir paruošimo nurodymų pačiame skripte](scripts/migrate-library-to-workspaces.sql).

PDF tikrinami baziniai formato požymiai; PDF vidinis natų turinys neatpažįstamas. Automatinio slinkimo, išorinio akordų katalogo importo ir septakordų palaikymo šiame etape nėra. Nepavykus fiziniam PDF valymui po DB transakcijos, registruojama klaida; automatinio pakartotinio valymo nėra. Programa neturi AI funkcijos. AI naudotas kuriant kodą / testus ir dokumentaciją – jo panaudojimas aprašytas architektūros dokumente.

## Dažniausios problemos

| Problema | Ką patikrinti |
| --- | --- |
| Docker rodo tik Client arba negali prisijungti prie Engine | Paleisti Docker Desktop ir palaukti, kol paruošti Linux konteineriai |
| `DB_PASSWORD is missing` arba klaida apie DB_PASSWORD | Nustatyti kintamąjį tame pačiame terminale, kuriame vykdomas Compose |
| `password authentication failed` | Naudoti tikrą esamo DB tomo slaptažodį; vien nauja aplinkos reikšmė jo nepakeičia |
| Trūksta JWT rakto / netinkamas Base64 | Nustatyti galiojantį JWT_SECRET: Compose terminale arba atitinkamai Main / Maven Runner |
| 8080 / 5432 užimtas | Naudoti APP_PORT / DB_PORT arba sustabdyti kitą tame prievade veikiančią programą |
| Nėra komandos `mvn` | Naudoti IntelliJ Maven → Lifecycle → verify; Docker surinkimui vietinio Maven nereikia |
| Main nemato Compose slaptažodžio | Įrašyti reikiamus kintamuosius atskirai į IntelliJ Main / Maven Runner |
| Naujoje vietinėje DB neveikia debesijos paskyra | Užsiregistruoti vietoje arba naudoti viešą Render adresą |
| Veikia senas kodas | Po Git atnaujinimo perkurti Docker atvaizdą; Render rankiniu būdu diegti naują commit |
| Puslapis rodo senus valdiklius | Perkrauti programą ir naršyklėje paspausti Ctrl+F5 |
| `Pritaikyti man` nepateikia rezultato | Savo asmeninėje erdvėje išsaugoti tinkamos dermės patogias tonacijas; kūriniui pridėti originalią tonaciją ir akordus |
| PDF saugykla nepasiekiama | Vietoje tikrinti tomo prieigą; debesijoje – privatų scores bucket, SUPABASE_URL ir serverio Secret key |
