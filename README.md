# Natomanija

Muzikinių kūrinių bibliotekos ir akordų transponavimo internetinės sistemos prototipas. II etapo pagrindinis modulis – akordų transponavimas: vartotojas pateikia akordus, sistema juos patikrina, apskaičiuoja poslinkį ir pateikia rezultatą arba įvesties klaidą.

## Galimybės

- Transponuoti akordų seką pasirinktu pustonių skaičiumi arba pagal pradinę ir tikslinę tonaciją.
- Tikrinti akordų ir tonacijų įvestį, išsaugoti mažorinį arba minorinį akordo tipą.
- Pasirinkti demonstracinį naudotoją A arba B ir atidaryti jo biblioteką.
- Pridėti kūrinį, pakeisti jo pavadinimą ir išsaugoti duomenis MySQL.
- Bibliotekos kūrinio akordus perkelti į transponavimo formą.
- Atskirti naudotojų kūrinius serverio pusėje, tikrinant kūrinio savininką.
- Naudoti sąsają kompiuterio arba telefono ekrane.

Transponavimo rezultatas pateikiamas peržiūrai. Šis veiksmas nepakeičia bibliotekoje išsaugotų originalių kūrinio akordų ir tonacijos.

## Technologijos ir reikalingi įrankiai

| Technologija / įrankis | Versija / paskirtis |
| --- | --- |
| Java JDK | 21; kūrimui naudota Microsoft JDK 21.0.13.0.2 |
| Maven | 3.9.x; kūrimui naudota 3.9.16, galima naudoti IntelliJ integruotą Maven |
| Spring Boot | 4.0.9 |
| Spring Web MVC | HTTP API ir integruotas serveris |
| Spring Data JPA / Hibernate | Duomenų saugojimas ir užklausos |
| MySQL Server | 8.x; kūrimui naudota 8.0.46 |
| HTML, CSS, JavaScript | Naršyklės sąsaja, užklausos per `fetch` |
| JUnit Jupiter / Spring Boot Test | Modulio ir duomenų izoliavimo testai |
| IntelliJ IDEA | Pasirenkama kūrimo ir paleidimo aplinka |
| Git | Repozitorijos parsisiuntimas ir versijavimas |

Priklausomybės aprašytos `Natomanija/pom.xml`. Jame papildomai nustatytos `logback.version=1.6.5`, `json-smart.version=2.6.1`, `jackson-bom.version=3.1.8` versijos. Thymeleaf priklausomybė pridėta, tačiau dabartinė sąsaja pateikiama iš statinių HTML, CSS ir JavaScript failų.

Atskiro Node.js, npm ar išorinio web serverio programai paleisti nereikia. MySQL Workbench neprivalomas: duomenų bazę galima sukurti ir MySQL komandų eilutės klientu.

## Pradinis paruošimas

### 1. Parsisiųsti projektą

```powershell
git clone https://github.com/sashames-boop/PROGRAM-SISTEM-PROJEKTAVIMAS.git
cd PROGRAM-SISTEM-PROJEKTAVIMAS/Natomanija
```

Toliau pateiktas Maven komandas vykdyti aplanke `Natomanija`, kuriame yra `pom.xml`. Maven Wrapper projekte dar nepridėtas.

### 2. Paruošti MySQL

Paleisti MySQL serverį. Prisijungus prie jo su savo MySQL naudotoju, vykdyti:

```sql
CREATE DATABASE IF NOT EXISTS natomanija CHARACTER SET utf8mb4;
```

Naudotojas turi turėti šios bazės duomenų skaitymo, keitimo ir lentelių kūrimo bei struktūros keitimo teises. Galima naudoti jau kitam vietiniam projektui įdiegtą MySQL serverį.

Lentelių kurti ranka nereikia. Spring Boot paleidimo metu Hibernate jas paruošia pagal Java `@Entity` klases. Naudojama `ddl-auto=update`, todėl išsaugoti duomenys išlieka tarp paleidimų.

### 3. Nustatyti konfigūraciją

Faile `Natomanija/src/main/resources/application.properties` naudojama:

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/natomanija
spring.datasource.username=${DB_USER}
spring.datasource.password=${DB_PASSWORD}
spring.jpa.hibernate.ddl-auto=update
```

| Aplinkos kintamasis | Ką nustatyti |
| --- | --- |
| `DB_USER` | Savo MySQL naudotojo vardą |
| `DB_PASSWORD` | To MySQL naudotojo slaptažodį |

Jei MySQL veikia kitu adresu ar prievadu, pakeisti `spring.datasource.url`. Naudoti savo prisijungimo duomenis; tikrų slaptažodžių į Git nekelti. API raktų ir `.env` failo dabartinei konfigūracijai nereikia.

## Paleidimas per IntelliJ IDEA

Šis variantas patogus, jeigu terminale nėra `mvn` komandos.

1. Atidaryti `Natomanija/pom.xml` kaip Maven projektą ir palaukti, kol bus įkeltos priklausomybės.
2. Projekto SDK ir Maven Runner JRE pasirinkti **Java 21**.
3. Atidaryti `org.example.Main` ir sukurti jos paleidimo konfigūraciją, jeigu tokios dar nėra.
4. `Run → Edit Configurations → Main → Environment variables` įrašyti `DB_USER` ir `DB_PASSWORD`.
5. Paleisti `Main` klasę ir naršyklėje atidaryti [http://localhost:8080](http://localhost:8080).

Programą sustabdyti IntelliJ mygtuku **Stop**. Pirmam paleidimui reikalingas interneto ryšys Maven priklausomybėms atsisiųsti.

## Paleidimas viena komanda per terminalą

Prieš pirmą terminalo paleidimą įdiegti JDK 21 ir Maven, nustatyti `JAVA_HOME` bei įtraukti Maven į `PATH`. Patikrinti:

```powershell
java -version
mvn -version
```

Maven išvestyje taip pat turi būti naudojama Java 21.

PowerShell terminale nustatyti DB prisijungimą. Slaptažodis įvedamas paslėptai:

```powershell
$env:DB_USER = Read-Host 'MySQL naudotojas'
$natomanijaDbPassword = Read-Host 'MySQL slaptažodis' -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $natomanijaDbPassword).Password
```

Atlikus šį paruošimą, aplanke `Natomanija` programa paleidžiama viena komanda:

```powershell
mvn spring-boot:run
```

Atidaryti [http://localhost:8080](http://localhost:8080). Sustabdyti su `Ctrl+C`.

Aplinkos kintamieji galioja šiam PowerShell langui ir jo paleidžiamiems procesams. Atidarius naują terminalą, juos nustatyti iš naujo. IntelliJ `Main` konfigūracijos kintamieji automatiškai nepersiduoda terminalui ar Maven užduotims.

## Pavyzdiniai duomenys ir naudotojų atskyrimas

`DemoDataInitializer` paleidžiant programą pagal el. paštą suranda arba sukuria du naudotojus. Jeigu naudotojo biblioteka tuščia, pridedamas jo demonstracinis kūrinys.

| Pasirinkimas | Naudotojas | El. paštas | Pradinis kūrinys | Tonacija | Akordai |
| --- | --- | --- | --- | --- | --- |
| A | Naudotojas A | `demo-a@example.com` | Kūrinys A | C | C Am F G |
| B | Naudotojas B | `demo-b@example.com` | Kūrinys B | G | G Em C D |

Esami pavadinimai ir kūriniai paleidžiant neatstatomi. ID generuoja duomenų bazė, todėl demonstracijoje jų nekoduoti kaip `1` ar `2` – naudoti API grąžintą ID.

Demonstracinis pasirinkimas A/B išsaugo `userId` serverio HTTP sesijoje. Bibliotekos sąrašas atrenkamas pagal `userId`, o atskiras kūrinys ieškomas pagal **kūrinio ID ir naudotojo ID kartu**. Svetimo kūrinio skaitymas ir pavadinimo keitimas atmetami serverio pusėje.

A/B pasirinkimas skirtas duomenų atskyrimo demonstracijai. Registracija ir prisijungimas su slaptažodžiu dar neįgyvendinti; demonstracinį naudotoją galima laisvai pasirinkti.

## Transponavimo taisyklės

- Palaikomi baziniai mažoriniai ir minoriniai akordai, pvz., `C`, `Am`, `F#`, `Bbm`. Akordus atskirti tarpais; rekomenduojama rašyti didžiosiomis natų raidėmis.
- Priimamas diezų ženklas `#` ir bemolių poros `Db/D♭`, `Eb/E♭`, `Gb/G♭`, `Ab/A♭`, `Bb/B♭`.
- Išvestyje naudojama seka `C C# D D# E F F# G G# A A# B`, išsaugant minorinę priesagą `m`.
- Pagal tonaciją transponuojama tarp dviejų mažorinių arba dviejų minorinių tonacijų. Mažoras į minorą ir minoras į mažorą nekeičiamas.
- Pasirenkamas trumpiausias intervalas 12 pustonių cikle. Vienodo atstumo atveju pasirenkama `+6`.
- Poslinkio režime galima pateikti teigiamą arba neigiamą sveiką pustonių skaičių.
- Neatpažintas akordas atmetamas su klaida; dalinis rezultatas negrąžinamas.

## Automatiniai testai

Vykdyti aplanke `Natomanija`, paruošus tą pačią DB konfigūraciją:

```powershell
mvn test
```

MySQL turi veikti. Programos HTTP serverio testams paleisti nereikia.

IntelliJ alternatyva: **Maven → Lifecycle → test**. Šiam variantui `Settings → Build, Execution, Deployment → Build Tools → Maven → Runner` nustatyti Java 21 ir aplinkos kintamuosius `DB_USER`, `DB_PASSWORD`. Atskirą JUnit testą paleidžiant žalia rodykle, šiuos kintamuosius nustatyti tos JUnit konfigūracijos aplinkoje.

| Testų klasė | Skaičius | Kas tikrinama |
| --- | --- | --- |
| `TranspositionTest` | 7 | C → E; F# → G su natų ciklo perėjimu; klaidingas `BS`; bemoliai `B♭` ir `B♭m`; trumpiausias intervalas `-3`; pasirinkimas `+6`; mažoro keitimo į minorą atmetimas |
| `LibraryIsolationTest` | 2 | B nemato A kūrinio sąraše ir negali jo perskaityti; B negali pakeisti A kūrinio pavadinimo, DB išlieka pradinis pavadinimas ir savininkas |

Iš viso dabartiniame kode yra **9 testai**. Sėkmingo paleidimo požymiai: `BUILD SUCCESS`, `Failures: 0`, `Errors: 0`. Ataskaitos sukuriamos `Natomanija/target/surefire-reports/`.

`LibraryIsolationTest` naudoja tikrą sukonfigūruotą MySQL bazę ir `DemoDataInitializer` paruoštus naudotojus. Redagavimo testas sukuria savo testinį kūrinį; jo transakcija po testo atšaukiama. Tai bibliotekos paslaugos integraciniai testai, o ne naršyklės sąsajos testai.

## Demonstravimas atsiskaitymo metu

### 1. Pagrindinė funkcija ir klaidos

1. Atidaryti `http://localhost:8080`.
2. Poslinkio formoje pateikti `C Am F G` ir `4`. Rezultatas: `E C#m A B`.
3. Tonacijų formoje pateikti `C` → `A` ir `C Am F G`. Rezultatas: `-3 pustoniai | A F#m D E`.
4. Pateikti `C` → `F#`. Intervalas turi būti `+6`.
5. Akordų sekoje įrašyti `BS`. Turi būti pateikta klaida, įvardijanti neteisingą akordą.
6. Pateikti `C` → `Am`. Turi būti atmestas skirtingų dermių keitimas.

### 2. Biblioteka ir duomenų išsaugojimas

1. Pasirinkti A ir spausti **Atidaryti biblioteką**. Rodomi jo kūriniai, įjungiama pridėjimo forma.
2. Pridėti kūrinį su pavadinimu, tonacija `C` ir akordais `C Am F G`. Autorius neprivalomas.
3. Iš naujo atidaryti biblioteką ir patikrinti, kad kūrinys išliko.
4. Pakeisti kūrinio pavadinimą, spausti **Išsaugoti**, iš naujo atidaryti biblioteką ir patikrinti rezultatą.
5. Spausti **Pasirinkite transponavimui**, viršutinėje formoje pakeisti tikslinę tonaciją į `E` ir spausti **Transponuoti į pasirinktą tonaciją**. Pradiniai kūrinio duomenys DB nesikeičia.
6. Atidaryti B biblioteką: A pridėto kūrinio joje neturi būti.
7. Pabandyti pridėti kūrinį su akordu `BS` arba išsaugoti pavadinimą iš vien tarpų. Turi būti rodoma įvesties klaida.

Pridedant kūrinį privalomi pavadinimas, tonacija ir akordai. Pavadinimui, autoriui ir normalizuotai akordų sekai taikoma 255 simbolių riba. Akordai išsaugomi standartine rašyba su diezais.

### 3. Tiesioginės svetimo kūrinio prieigos atmetimas

Vien sąrašų palyginimo nepakanka serverio patikrai. Toliau pateiktą bloką galima vykdyti F12 konsolėje, atidarius programos puslapį. Jis parenka A kūrinį, persijungia į B, bando jį skaityti ir keisti, tada grįžta į A bei patikrina pavadinimą.

```javascript
(async () => {
    async function selectUser(profile) {
        const response = await fetch('/api/demo/select-user', {
            method: 'POST',
            body: new URLSearchParams({ profile })
        });
        if (!response.ok) throw new Error(await response.text());
    }

    await selectUser('A');
    const list = await fetch('/api/songs');
    if (!list.ok) throw new Error(await list.text());
    const [song] = await list.json();
    if (!song) throw new Error('A biblioteka tuščia.');

    await selectUser('B');
    const read = await fetch(`/api/songs/${song.id}`);
    console.log('B skaito A kūrinį; laukiama 404:', read.status);

    const edit = await fetch(`/api/songs/${song.id}/title`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ title: 'Neleistinas pakeitimas' })
    });
    console.log('B keičia A kūrinį; laukiama 404:', edit.status);

    await selectUser('A');
    const own = await fetch(`/api/songs/${song.id}`);
    if (!own.ok) throw new Error(await own.text());
    const unchanged = await own.json();
    console.log('A skaito savo kūrinį; laukiama 200:', own.status);
    console.log('Pavadinimas nepakito; laukiama true:',
        unchanged.title === song.title);
})().catch(console.error);
```

Atmestos užklausos gali būti pažymėtos raudonai naršyklės konsolėje – šiuo atveju laukiama būtent HTTP 404. Po konsolės demonstracijos iš naujo atidaryti A biblioteką, kad sąsaja atitiktų sesijos pasirinkimą.

To paties naršyklės profilio skirtukai dalijasi sesijos slapuku. Dviem nepriklausomiems klientų kontekstams naudoti įprastą ir privatų naršyklės langus arba skirtingas naršykles.

### 4. Testų rezultatai

Paleisti `mvn test` arba IntelliJ Maven `test` ir parodyti testų suvestinę: 7 transponavimo testai bei 2 klientų duomenų izoliavimo testai.

## API santrauka

| Metodas ir adresas | Įvestis | Sėkmės atsakymas |
| --- | --- | --- |
| `POST /api/transpose` | Formos laukai `progression`, `steps` | 200, transponuota akordų seka |
| `POST /api/transpose-by-key` | Formos laukai `startKey`, `endKey`, `progression` | 200, intervalas ir akordai |
| `POST /api/demo/select-user` | Formos laukas `profile=A` arba `profile=B` | 200, naudotojas pasirinktas sesijoje |
| `GET /api/songs` | Sesija | 200, pasirinkto naudotojo kūrinių JSON sąrašas |
| `GET /api/songs/{songId}` | Sesija ir kūrinio ID | 200, savas kūrinys |
| `POST /api/songs` | Sesija ir JSON su `title`, `artist`, `originalKey`, `progression` | 201, sukurtas kūrinys; `artist` neprivalomas |
| `PATCH /api/songs/{songId}/title` | Sesija ir JSON `{"title":"Naujas pavadinimas"}` | 200, atnaujintas kūrinys |

Bibliotekos užklausoms be pasirinkto naudotojo grąžinama **401**. Svetimam arba neegzistuojančiam kūriniui grąžinama **404**. Netinkamai įvesčiai pagal įgyvendintas validavimo taisykles grąžinama **400**. Kūrinio savininkas nustatomas iš sesijos; jo nereikia pateikti JSON užklausoje.

## Projekto struktūra ir atsakomybės

```text
Natomanija/
  pom.xml
  src/main/java/org/example/
    Main.java           Spring Boot paleidimas
    transposition/      Akordų transponavimo logika ir jos HTTP valdiklis
    controller/         Bibliotekos HTTP API ir sesijos naudotojo pasirinkimas
    service/            Bibliotekos operacijos, įvesties ir savininko tikrinimas
    library/            User, Song, repository ir demonstracinių duomenų paruošimas
  src/main/resources/
    application.properties
    static/             index.html, app.js, style.css
  src/test/java/org/example/
    transpose/          Transponavimo modulio testai
    service/            Bibliotekos izoliavimo testai
```

Naršyklės `app.js` surenka formų duomenis ir siunčia HTTP užklausas valdikliams. `Transposition` atlieka muzikinius skaičiavimus nepriklausomai nuo naršyklės ir DB. Bibliotekos operacijos vykdomos per `LibraryService`, o repository klasės kreipiasi į MySQL per Spring Data JPA.

Išvaizda keičiama `Natomanija/src/main/resources/static/style.css`: spalvos aprašytos `:root` bloke, `--accent` nustato pagrindinių mygtukų spalvą, `.page-header, main` – puslapio plotį, `.transposition-grid` – formų stulpelius, `@media` – išdėstymą mažame ekrane.

## Dažniausios problemos

| Problema | Ką daryti |
| --- | --- |
| `mvn` neatpažįstamas | Naudoti IntelliJ Maven langą arba įdiegti Maven ir įtraukti į `PATH` |
| `release version 21 not supported` | Patikrinti Maven naudojamą JDK: `mvn -version`, `JAVA_HOME` arba Maven Runner JRE |
| `Access denied for user` | Patikrinti `DB_USER`, `DB_PASSWORD` ir teises prie `natomanija` bazės |
| `Communications link failure` / `Connection refused` | Paleisti MySQL, patikrinti jo adresą ir prievadą |
| `Unknown database 'natomanija'` | Sukurti bazę tame MySQL serveryje, į kurį jungiasi programa |
| `Unable to determine Dialect without JDBC metadata` | Konsolėje rasti ankstesnę JDBC klaidą; tikrinti prisijungimo konfigūraciją ir DB pasiekiamumą |
| Programa veikia, bet testai neprisijungia prie DB | Atskirai nustatyti DB kintamuosius Maven arba JUnit paleidimo konfigūracijoje |
| Užimtas 8080 prievadas | Sustabdyti ankstesnį programos procesą |
| Pakeitimai HTML, JS ar CSS nesimato | Paleisti programą iš naujo ir naršyklėje spausti `Ctrl+F5` |
| Negalima įvesti naujo kūrinio duomenų | Pasirinkti naudotoją ir sėkmingai atidaryti biblioteką; iki tol forma išjungta |
| `favicon.ico` grąžina 404 | Skirtuko ikonėlė nepridėta; tai netrukdo programos funkcijoms |

## II etapo apimtis ir tolesni darbai

II etape pateikiamas veikiantis transponavimo scenarijus, klaidų apdorojimas, atskirta programos logika, automatiniai testai ir dviejų demonstracinių naudotojų duomenų atskyrimas. Bibliotekos pridėjimas ir pavadinimo keitimas papildo pagrindinį scenarijų.

PDF natų peržiūra, automatinis slinkimas, progreso sekimas, kūrinių trynimas palikti tolesniam vystymui. Dabartinis paleidimas remiasi vietiniu MySQL.