# Palaikomumo bandymas: akordai su bosine nata

Data: 2026-12-14. Atributas: palaikomumas, vertinant pakeitimo lokalumą ir ankstesnio veikimo išlaikymą.

## Tikslas ir sėkmės kriterijai

I etape pasirinktas scenarijus: veikiančiam transponavimo moduliui pridėti formatą `C/G`, kad transponuojant iš C į D gautume `D/A`. `C/G` reiškia C akordą su G bosine nata; abi natos perkeliamos tuo pačiu pustonių skaičiumi.

Tikriname, ar po paruošiamo atsakomybių atskyrimo:

- naujas formatas veikia keičiant vieną produkcinį komponentą `Transposition`;
- nekeičiami kontroleriai, paslaugos, DB schema ir HTML / JavaScript;
- visi ankstesni testų failai lieka nepakeisti ir jų testai praeina;
- nauji formato ir integracijos testai praeina;
- esama sąsaja ir API perduoda naują formatą be papildomų pakeitimų.

Tai vienas konkretus transponavimo modulio keičiamumo bandymas. Jis neparodo visų įmanomų sistemos pakeitimų kainos; programavimo laikas nematuotas.

## Paruošimas ir palyginimas su I etapu

Pradinis Git commit: `5f6869996095a2b3eb9f5aa8e6667b498ac2cc8d`.

Prieš pridedant formatą aptiktas susiejimas: LibraryService ir WorkspaceTranspositionService vienai tonacijai normalizuoti naudojo `transposeByStep(..., 0)`, skirtą akordų sekoms. Išplėtus sekų gramatiką, `C/G` galėtų būti priimtas ir kaip saugomo kūrinio tonacija. Todėl pirmiausia pridėtas griežtas `normalizeKey` metodas ir pakeistos dvi jo kvietimo vietos paslaugose. Rinkinio preferredKeys tikrinimas jau naudojo atskirą griežtą tonacijų kelią, todėl jo keisti nereikėjo.

Šis paruošimas **keičia tris produkcinius failus**, o ne vieną. Jis sąmoningai atskirtas nuo vėlesnio formato bandymo; negalima teigti, kad nuo pradinio commit iki viso galutinio sprendimo kitų sluoksnių visai nekeitėme. Lyginant su I etapu, patikslinta bandymo atskaitos bazė: naujo formato lokalumas vertinamas po aprašyto tonacijų / sekų atsakomybių atskyrimo. Atributas ir C/G scenarijus išlieka tie patys.

Paruošimo palyginimas: [paruosimas.patch](palaikomumas/paruosimas.patch). Pridėti 3 TranspositionKeyTest testai; visi 176 ankstesni testai ir šie 3 testai praėjo. Taip gauta 179 testų bazė prieš slash formato pridėjimą.

## Sprendimas kode

- `Natomanija/src/main/java/org/example/transposition/Transposition.java`: `parseChord` tikrina vieną akordą arba akordo / bosinės natos porą. Bosinė nata neturi mažoro / minoro žymos `m`.
- `transposeByStep` pirmiausia patikrina visą seką ir tik tada formuoja galutinę išvestį. Klaidingas akordas nurodomas išimtyje; dalinio atsakymo nėra.
- `transposeNote` perkelia vieną natą 12 pustonių cikle ir išlaiko pagrindinio akordo `m`. Jis naudojamas abiem `/` pusėms.
- `normalizeKey` ir tonacijas naudojantys `transpose` / `transpositionIndex` išlaiko griežtą vienos tonacijos gramatiką. `C/G` tinka sekos lauke, tačiau netinka originalKey, startKey, endKey ar preferredKeys.
- Prie `parseChord` yra komentaras, pažymintis palaikomumo bandymui skirtą logiką.

Viešos transponavimo užklausos ir atsakymai lieka tokie patys. Esamas OutputNotation formatavimas bemoliais apdoroja ir bosines natas, pvz., `Bm/F#` tampa `Bm/Gb`. Originali kūrinio seka neperrašoma transponuojant.

Palaikomi baziniai mažoriniai / minoriniai akordai su viena bosine nata, pvz., `C/G`, `Am/E`, `F#/C#`, `B♭m/F`. `C7/G`, `C/Gm`, `C//G` ir `C/G/E` atmetami. Septakordai ir kiti nauji akordų tipai šiuo bandymu nepridėti.

## Faktiniai rezultatai

| Etapas | Faktinis rezultatas |
| --- | --- |
| Paruošta bazė be slash formato | 179 testai, 0 failures, 0 errors, 0 skipped |
| Naujas C/G → D/A testas su baze | Tikėtina nesėkmė: 1 testas, IllegalArgumentException su C/G |
| Galutinis `mvn verify` | 192 testai, 0 failures, 0 errors, 0 skipped; surinktas JAR |
| Produkciniai skirtumai nuo paruoštos bazės | Tik Transposition.java; kitų produkcinių failų pakeitimų nėra |
| Ankstesni testai | Visi 16 originalių testų failų nepakeisti pagal SHA-256; jų 176 testai praėjo |
| Nauji testai | 3 tonacijų, 10 slash formato ir 3 paslaugų integracijos testai |
| Naršyklė | Esamos formos, tikras HTTP / JWT / PostgreSQL, išsaugojimas / perkrovimas ir FLATS praėjo; JS vykdymo klaidų nėra |
| Testinių duomenų valymas | User / Workspace / Membership / Song / PreferredKey / Progress kiekiai prieš ir po: 3 / 3 / 4 / 3 / 4 / 1 |

Pavyzdžiai iš testų:

| Įvestis | Veiksmas | Išvestis |
| --- | --- | --- |
| `C/G` | C → D | `D/A` |
| `C/G Am/E F/C G/D` | C → D | `D/A Bm/F# G/D A/E` |
| `C/G Am/E` | C → A | `A/E F#m/C#` |
| `B/F# B/B` | +1 pustonis | `C/G C/C` |
| `Db/Ab B♭m/F` | 0 pustonių, SHARPS | `C#/G# A#m/F` |
| `C/G Am/E F/C G/D` | C → D, FLATS | `D/A Bm/Gb G/D A/E` |

Įrodymai:

- [Paruoštos bazės kodas](palaikomumas/baze/Transposition.java.txt), [kontrolinės sumos](palaikomumas/baze/manifestas.json) ir [179 testų suvestinė](palaikomumas/baze/testu-rezultatai.json).
- [Tikėtina nesėkmė prieš formato įgyvendinimą](palaikomumas/pries-pakeitima.json).
- [Tik formato pakeitimo palyginimas](palaikomumas/formato-pakeitimas.patch).
- [192 testų ir failų palyginimo rezultatas](palaikomumas/rezultatai.json).
- [Naršyklės patikros scenarijai ir rezultatas](palaikomumas/narsykles-patikra.json).

![Esama kūrinio kortelė su nauju formatu ir bemolių rezultatu](palaikomumas/narsykles-patikra.png)

## Kaip pakartoti

Sąlygos: Java 21, Maven, veikianti vietinė PostgreSQL DB ir DB_USER / DB_PASSWORD / JWT_SECRET pagal README. Naujos priklausomybės nereikalingos. Bazė tikrinta su PostgreSQL 17 konteineryje; Maven testai jungiasi prie vietinės DB, ne prie Supabase. Esamos testinės paskyros nereikalingos, testai kuria savas; integracinės testų transakcijos atšaukiamos.

Galutinėje versijoje aplanke `Natomanija` vykdyti:

```powershell
mvn verify
```

Tik naujus formato ir integracijos testus:

```powershell
mvn "-Dtest=TranspositionKeyTest,TranspositionSlashTest,SlashChordIntegrationTest" test
```

IntelliJ taip pat galima paleisti šias tris klases arba Maven Lifecycle verify, naudojant sukonfigūruotą Maven Runner aplinką.

Norint pakartoti bazę ir tikėtiną nesėkmę, naudoti **atskirą repozitorijos kopiją**, nes laikinai pakeičiamas modulio šaltinis. Repozitorijos šaknyje, PowerShell terminale, po DB / aplinkos paruošimo:

```powershell
$modulePath = Join-Path (Get-Location) 'Natomanija/src/main/java/org/example/transposition/Transposition.java'
$finalModuleBytes = [System.IO.File]::ReadAllBytes($modulePath)
$baselineReport = Get-Content 'docs/palaikomumas/baze/testu-rezultatai.json' -Raw | ConvertFrom-Json
$baselineTests = ($baselineReport.classes | ForEach-Object { $_.name }) -join ','
try {
    Copy-Item 'docs/palaikomumas/baze/Transposition.java.txt' -Destination $modulePath
    Push-Location 'Natomanija'
    try {
        mvn "-Dtest=$baselineTests" test
        if ($LASTEXITCODE -ne 0) { throw 'Bazes testai nepraejo.' }
        mvn '-Dtest=TranspositionSlashTest#transposesMajorChordAndBassFromCToD' test
        if ($LASTEXITCODE -eq 0) { throw 'Baze netiketai prieme C/G.' }
        Write-Host 'Tiketa C/G nepalaikymo klaida gauta.'
    } finally { Pop-Location }
} finally {
    [System.IO.File]::WriteAllBytes($modulePath, $finalModuleBytes)
}
```

Tikėtina bazė: 179 praėję testai; antras Maven vykdymas sąmoningai turi baigtis nesėkme su `Neatpažintas akordas arba tonacija: C/G`. Galutinis šaltinis atkuriamas finally bloke. Po to aplanke Natomanija vėl paleisti `mvn verify`: tikėtini 192 praėję testai. Jei buvo kitokia ryšio / paleidimo klaida, tai nelaikoma C/G nepalaikymo įrodymu; reikia patikrinti konkrečią išimtį.

Naršyklėje, paleidus **atnaujintą** Java / Docker versiją, prisijungti ir formoje „Transponavimas pagal tonaciją“ pateikti C, D ir C/G; tikėtinas D/A. Pridėti kūrinį su tonacija C ir seka C/G Am/E F/C G/D, kortelėje transponuoti į D, išsaugoti patogią tonaciją D ir pasirinkti FLATS. „Pritaikyti man“ turi pateikti D/A Bm/Gb G/D A/E, o po puslapio perkrovimo originalas turi likti C/G Am/E F/C G/D. Bandymui naudoti savo testinį kūrinį.

## Išvada ir diegimas

Pagal patikslintą atskaitos bazę sėkmės kriterijai pasiekti: naujas formatas lokalizuotas viename produkciniame modulyje, ankstesnis testuotas veikimas išliko, esami naudotojo srautai veikia. Paruošiamasis dviejų paslaugų kvietimų pakeitimas atskleidė buvusį susiejimą ir nėra slepiamas nuo palyginimo su I etapu.

Patikros atliktos vietoje. Veikiantys naudotojos Docker konteineriai ir Render versija automatiškai neatnaujinti. Vietiniam Docker variantui, su nustatytais aplinkos kintamaisiais, naudoti `docker compose up -d --build app`. Debesijai po commit / push pasirinkti Render paslaugoje Manual Deploy → Deploy latest commit. Automatiniai diegimai po kiekvieno push konfigūracijoje išjungti.
