# Warianty zadań kognitywnych

## 1. PFT – wydajność liter

| Litera | M (SD) | Względem K | Decyzja |
|---|---|---|---|
| **K** | 10,5 (3,0) | 1,00 | ✅ wariant 1 |
| **P** | 10,3 (3,5) | 0,98 | ✅ – też PROCESS-2 |
| **M** | 9,7 (2,8) | 0,92 | ✅ – rekomendowana przez autorów |
| W | 9,3 (3,8) | 0,89 | ❌ – *w* przed bezdźwięczną czytane jak *f* |
| S | 9,1 (3,4) | 0,87 | ❌ dwuznaki sz, si |
| **L** | 9,1 (3,5) | 0,87 | ✅ – rekomendowana przez autorów |
| **Z** | 9,0 (3,5) | 0,86 | ✅ – rekomendowana przez autorów |
| F | 7,6 (3,2) | 0,72 | ❌ wyraźnie trudniejsza |
| A | 6,8 (3,4) | 0,65 | ❌ wyraźnie trudniejsza |


## 2. SFT – wydajność kategorii
Każde badanie podało zwierzęta i co najmniej jedną inną kategorię u tych samych osób. Dlatego wydajność kategorii liczymy **względem zwierząt w tym samym badaniu**.

| Kategoria | Wynik (60 s) | Zwierzęta w tym badaniu | Względem zwierząt |
|---|---|---|---|
| **zwierzęta** | 14,9 – 22,4 | – | 1,00 |
| **rzeczy, które można kupić w supermarkecie** | 19,2 | 18,6 | **1,03** |
| **części ciała** | 17,7 | 18,3 | **0,97** |
| **ubrania** | 17,8 – ale w **90 s** | 18,6 | ≤ 0,96 |
| **nazwy miast** | 19,3 | 22,4 | **0,86** |
| *nazwy rzek* | 14,7 | 22,4 | 0,66 |
| *przedmioty ostre* | 7,6 / 12,6 | 14,9 / 22,4 | 0,51 / 0,56 |
| *wyroby skórzane* | 9,5 | 18,6 | 0,51 |

## 3. CTD – obrazki

| Obrazek | Rodzaj | Pochodzenie |
|---|---|---|
| **Cookie Theft** | jedna scena | BDAE (Goodglass, Kaplan, Weintraub) | 
| **Broken Window** | historyjka, 4 obrazki | Lise Menn i zespół | 
| **Picnic** | jedna scena | WAB-R (Kertesz 2007) | 
| **Refused Umbrella** | historyjka, 6 obrazków | zamówiony przez AphasiaBank | 
| **Cat Rescue** | jedna scena z historią | Nicholas, Brookshire | 

- W rotacji sceny przeplatają się z historyjkami, więc dwie historyjki nie wypadają w kolejnych tygodniach.
- Obrazki mają różną liczbę jednostek informacyjnych. Dlatego worker ocenia odsetek jednostek obrazka, które padły (`n_info_units / len(info_units)`), a nie ich liczbę.

---

## 4. Wiersze w `voice.task_variants`

15 wierszy z migracji seedującej. W każdym wierszu `id` to nowe `uuid4`, a `active` = `true`. Pozostałe kolumny są niżej.

### SFT

```json
[
  {
    "task": "SFT", "position": 1, "code": "SFT_ANIMALS",
    "instruction_text": "Wymień jak najwięcej zwierząt. Masz na to minutę.",
    "params": {"category_code": "ANIMALS", "category": "zwierzęta", "time_limit_s": 60, "relative_yield": 1.00, "lexicon": [...]}
  },
  {
    "task": "SFT", "position": 2, "code": "SFT_CITIES",
    "instruction_text": "Wymień jak najwięcej nazw miast, polskich albo zagranicznych. Masz na to minutę.",
    "params": {"category_code": "CITIES", "category": "nazwy miast", "time_limit_s": 60, "relative_yield": 0.86, "lexicon": [...]}
  },
  {
    "task": "SFT", "position": 3, "code": "SFT_BODY_PARTS",
    "instruction_text": "Wymień jak najwięcej części ciała. Masz na to minutę.",
    "params": {"category_code": "BODY_PARTS", "category": "części ciała", "time_limit_s": 60, "relative_yield": 0.97, "lexicon": [...]}
  },
  {
    "task": "SFT", "position": 4, "code": "SFT_CLOTHES",
    "instruction_text": "Wymień jak najwięcej rodzajów ubrań. Masz na to minutę.",
    "params": {"category_code": "CLOTHES", "category": "ubrania", "time_limit_s": 60, "relative_yield": 0.96, "lexicon": [...]}
  },
  {
    "task": "SFT", "position": 5, "code": "SFT_SUPERMARKET",
    "instruction_text": "Wymień jak najwięcej rzeczy, które można kupić w supermarkecie. Masz na to minutę.",
    "params": {"category_code": "SUPERMARKET", "category": "rzeczy, które można kupić w supermarkecie", "time_limit_s": 60, "relative_yield": 1.03, "lexicon": [...]}
  }
]
```

| Pole `params` | Typ | 📱 | Znaczenie |
|---|---|---|---|
| `category_code` | str | | stały kod kategorii (= sufiks `code`) |
| `category` | str | 📱 | nazwa kategorii do wyświetlenia na ekranie |
| `time_limit_s` | int | 📱 | czas zadania w sekundach |
| `relative_yield` | float > 0 | | oczekiwana liczba poprawnych słów względem zwierząt (§2) |
| `lexicon` | list[str], niepusta | | lematy kategorii (małe litery, z polskimi znakami); §5.1 |

### PFT

```json
[
  {
    "task": "PFT", "position": 1, "code": "PFT_K",
    "instruction_text": "Wymień jak najwięcej słów zaczynających się na literę K. Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
    "params": {"letter": "k", "time_limit_s": 60, "relative_yield": 1.00}
  },
  {
    "task": "PFT", "position": 2, "code": "PFT_L",
    "instruction_text": "Wymień jak najwięcej słów zaczynających się na literę L. Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
    "params": {"letter": "l", "time_limit_s": 60, "relative_yield": 0.87}
  },
  {
    "task": "PFT", "position": 3, "code": "PFT_P",
    "instruction_text": "Wymień jak najwięcej słów zaczynających się na literę P. Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
    "params": {"letter": "p", "time_limit_s": 60, "relative_yield": 0.98}
  },
  {
    "task": "PFT", "position": 4, "code": "PFT_Z",
    "instruction_text": "Wymień jak najwięcej słów zaczynających się na literę Z. Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
    "params": {"letter": "z", "time_limit_s": 60, "relative_yield": 0.86}
  },
  {
    "task": "PFT", "position": 5, "code": "PFT_M",
    "instruction_text": "Wymień jak najwięcej słów zaczynających się na literę M. Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
    "params": {"letter": "m", "time_limit_s": 60, "relative_yield": 0.92}
  }
]
```

| Pole `params` | Typ | 📱 | Znaczenie |
|---|---|---|---|
| `letter` | str, 1 znak, mała litera | 📱 | litera zadania |
| `time_limit_s` | int | 📱 | czas zadania w sekundach |
| `relative_yield` | float > 0 | | oczekiwana liczba poprawnych słów względem K (§1) |

### CTD

```json
[
  {
    "task": "CTD", "position": 1, "code": "CTD_COOKIE_THEFT",
    "instruction_text": "Opisz wszystko, co dzieje się na tym obrazku. Kiedy skończysz, naciśnij przycisk.",
    "params": {"image_key": "ctd_cookie_theft", "min_s": 15, "max_s": 180, "info_units": {...}, "reference": "..."}
  },
  {
    "task": "CTD", "position": 2, "code": "CTD_BROKEN_WINDOW",
    "instruction_text": "Te obrazki opowiadają historię. Opowiedz ją od początku do końca. Kiedy skończysz, naciśnij przycisk.",
    "params": {"image_key": "ctd_broken_window", "min_s": 15, "max_s": 180, "info_units": {...}, "reference": "..."}
  },
  {
    "task": "CTD", "position": 3, "code": "CTD_PICNIC",
    "instruction_text": "Opisz wszystko, co dzieje się na tym obrazku. Kiedy skończysz, naciśnij przycisk.",
    "params": {"image_key": "ctd_picnic", "min_s": 15, "max_s": 180, "info_units": {...}, "reference": "..."}
  },
  {
    "task": "CTD", "position": 4, "code": "CTD_REFUSED_UMBRELLA",
    "instruction_text": "Te obrazki opowiadają historię. Opowiedz ją od początku do końca. Kiedy skończysz, naciśnij przycisk.",
    "params": {"image_key": "ctd_refused_umbrella", "min_s": 15, "max_s": 180, "info_units": {...}, "reference": "..."}
  },
  {
    "task": "CTD", "position": 5, "code": "CTD_CAT_RESCUE",
    "instruction_text": "Ten obrazek opowiada historię. Opowiedz ją od początku do końca. Kiedy skończysz, naciśnij przycisk.",
    "params": {"image_key": "ctd_cat_rescue", "min_s": 15, "max_s": 180, "info_units": {...}, "reference": "..."}
  }
]
```

| Pole `params` | Typ | 📱 | Znaczenie |
|---|---|---|---|
| `image_key` | str | 📱 | nazwa pliku obrazka w zasobach APK |
| `min_s` | int | 📱 | najkrótsze nagranie w sekundach; wcześniej nie da się zakończyć |
| `max_s` | int | 📱 | nagranie kończy się automatycznie po tym czasie |
| `info_units` | dict[str, list[str]], niepusty | | jednostki informacyjne obrazka: jednostka → lematy, które ją oznaczają (jak `CTD_INFO_UNITS` w `04_features`); §5.2 |
| `reference` | str | | wzorcowy opis obrazka po polsku, do cechy *informativeness*; §5.2 |

---

## 5. Dane wariantów

Dane, które w §4 są skrócone do `[...]`, `{...}` i `"..."`. Pliki w `ml/task_variants/`:

| Plik | Zawartość |
|---|---|
| `build_lexicons.py` | skrypt, który buduje leksykony SFT |
| `sft_lexicons.json` | `params.lexicon` dla 5 kategorii SFT (wynik skryptu) |
| `ctd_params.json` | `params.info_units` i `params.reference` dla 5 obrazków CTD |
| `sources/wikidata_*.csv` | listy miast z Wikidata (migawki z 2026-11-17) |

Migracja seedująca kopiuje te dane do `params`.

### 5.1 SFT – leksykony

**Metoda:**
- **WordNet:** polskie lematy wybranych synsetów i wszystkich ich hiponimów. Korzystamy z Open Multilingual Wordnet 2.0, w którym polskie dane pochodzą ze Słowosieci (plWordNet). Czytamy go przez NLTK, tak jak WordNet w `04_features`.
- **Miasta:** zamiast WordNetu listy z Wikidata: miasta w Polsce, stolice państw i miasta powyżej 100 tys. mieszkańców (polskie nazwy).
- **Ręczne poprawki:**
  - `EXTRA`: częste słowa, których WordNet nie ma (*sukienka*, *garnitur*, *kiełbasa*…);
  - `EXCLUDE`: nazwy kategorii i podkategorii, które nie są egzemplarzami (*zwierzę*, *ptak*, *ubranie*; Gliwa 2019), oraz błędne trafienia.
- **Pominięte:** lematy z wielkiej litery, czyli łacińskie nazwy taksonów (*Bramidae*), poza kategorią miast.
- **Format:** lematy małymi literami, z polskimi znakami. Wielowyrazowe ze spacją (*agama kołnierzasta*).
- **Kontrola:** skrypt sprawdza, czy w każdym leksykonie są typowe odpowiedzi seniorów (`MUST_HAVE`). Obecnie brakuje 0 z nich.

| Kategoria | Synsety WordNet | `EXTRA` | `EXCLUDE` | Lematów |
|---|---|---|---|---|
| zwierzęta | `animal.n.01` | 17 (ryby, młode zwierząt) | 17 (*zwierzę*, *ptak*, *ryba*, *drób*…) | 2974 |
| nazwy miast | – (Wikidata) | – | 3 (*miasto*, *stolica*, *metropolia*) | 3923 |
| części ciała | `body_part.n.01` | 26 (*stopa*, *palec*, *włos*…) | 5 (*część ciała*, *narząd*…) | 775 |
| ubrania | `clothing.n.01`, `footwear.n.02`, `headdress.n.01`, `handwear.n.01` | 32 (*sukienka*, *garnitur*, *szalik*…) | 13 (*ubranie*, *odzież*, *dodatek*…) | 301 |
| supermarket | `food.n.01`, `food.n.02`, `beverage.n.01`, `toiletry.n.01`, `cleansing_agent.n.01`, `tissue.n.02`, `battery.n.02`, `light_bulb.n.01` | 40 (*kiełbasa*, *sok*, *papier toaletowy*…) | 16 (*jedzenie*, *produkt*, *posiłek*…) | 1161 |

Leksykony są szerokie: obejmują też słowa rzadkie i specjalistyczne (*kłykieć*, *ponczo*). Nie przeszkadza to, bo worker sprawdza tylko słowa, które senior faktycznie powiedział. Pozostałe błędne trafienia (np. *blizna* w częściach ciała) dopisujemy do `EXCLUDE`, gdy wyjdą w danych.

### 5.2 CTD – jednostki informacyjne i opisy wzorcowe

Skąd jednostki:
- **Broken Window, Refused Umbrella, Cat Rescue:** z list głównych pojęć (*main concepts*) Richardson i Dalton (2016, 2019), które podaje AphasiaBank. Każde pojęcie rozbite na postaci, przedmioty i czynności.
- **Cookie Theft:** lista `CTD_INFO_UNITS` z `04_features`, przetłumaczona na polski.
- **Picnic:** spisane z samego obrazka.

Worker zalicza jednostkę, gdy w lematyzowanym transkrypcie padnie co najmniej jedno z jej słów. Wynik to odsetek zaliczonych jednostek obrazka.

#### Cookie Theft (22 jednostki)

| Jednostka | Słowa |
|---|---|
| chłopiec | chłopiec, chłopak, chłopczyk, syn, brat |
| dziewczynka | dziewczynka, dziewczyna, córka, siostra |
| kobieta | kobieta, matka, mama, mamusia, pani, żona, gospodyni |
| kuchnia | kuchnia |
| ogród | ogród, podwórko, dwór, trawnik, ścieżka, drzewo, krzak, krzew |
| ciastko | ciastko, ciasteczko, herbatnik, biszkopt |
| słoik | słoik, puszka, pojemnik |
| taboret | taboret, taborecik, stołek |
| zlew | zlew, zlewozmywak |
| kran | kran |
| naczynia | naczynie, talerz, kubek, filiżanka, spodek, miska |
| ściereczka | ściereczka, ścierka, ręcznik |
| woda | woda |
| okno | okno |
| szafka | szafka, kredens, półka |
| zasłony | zasłona, firanka |
| podłoga | podłoga, kałuża |
| zabieranie | kraść, ukraść, podkradać, podkraść, wykradać, podbierać, brać, wziąć, zabierać |
| spadanie | spadać, spaść, upaść, przewracać, przewrócić, chwiać, przechylać |
| zmywanie | myć, zmywać, wycierać, wytrzeć, suszyć |
| przelewanie | przelewać, przelać, wylewać, wylać, rozlewać, cieknąć, kapać, zalewać |
| sięganie | sięgać, sięgnąć, prosić, wyciągać |

> Kobieta stoi w kuchni i wyciera talerz ściereczką, a woda przelewa się ze zlewu i wylewa na podłogę. Za jej plecami chłopiec stoi na taborecie, który się przewraca. Chłopiec wyjmuje ciastka ze słoika w szafce i podaje jedno siostrze. Dziewczynka sięga po ciastko i przykłada palec do ust. Przez otwarte okno z zasłonami widać ogród i ścieżkę. Na blacie stoją kubki i naczynia.

#### Broken Window (12 jednostek)

| Jednostka | Słowa |
|---|---|
| chłopiec | chłopiec, chłopak, chłopczyk, syn, dziecko |
| na dworze | dwór, podwórko, ogród, trawnik, boisko |
| piłka | piłka, piłeczka, futbolówka |
| gra | grać, kopać, kopnąć, bawić |
| okno | okno, szyba |
| zbicie szyby | zbić, stłuc, rozbić, wybić, roztrzaskać, przebić, wpaść, wlecieć |
| mężczyzna | mężczyzna, pan, tata, ojciec, sąsiad, dziadek |
| siedzenie | siedzieć, fotel, krzesło |
| zaskoczenie | zaskoczyć, przestraszyć, wystraszyć, zdziwić, zdenerwować, złościć, zły |
| lampa | lampa, lampka |
| podniesienie piłki | podnieść, złapać, trzymać, wziąć |
| wyglądanie przez okno | wyglądać, wyjrzeć, patrzeć, spojrzeć |

> Chłopiec gra w piłkę na podwórku przed domem. Kopie piłkę, która wybija szybę w oknie sąsiada. Mężczyzna siedzi w fotelu w domu i jest zaskoczony. Piłka przewraca i tłucze lampę. Mężczyzna podnosi piłkę i wygląda przez wybite okno.

#### Picnic (21 jednostek)

| Jednostka | Słowa |
|---|---|
| mężczyzna | mężczyzna, pan, mąż, ojciec, tata, facet |
| kobieta | kobieta, pani, żona, matka, mama, dziewczyna |
| chłopiec | chłopiec, chłopak, chłopczyk, syn |
| dziewczynka | dziewczynka, córka, dziecko |
| pies | pies, piesek |
| czytanie | czytać, książka, gazeta |
| nalewanie | nalewać, nalać, lać, termos, dzbanek, kubek, filiżanka |
| piknik | piknik, koc, kocyk, kosz, koszyk |
| radio | radio, magnetofon, radiomagnetofon |
| buty | but, sandał, klapek |
| latawiec | latawiec, puszczać |
| wędkowanie | łowić, wędkować, wędka, wędkarz, ryba |
| pomost | pomost, molo, kładka |
| żaglówka | żaglówka, łódka, łódź, żagiel, jacht |
| jezioro | jezioro, woda, rzeka, zatoka, staw |
| zamek z piasku | zamek, piasek, piaskownica, budować |
| wiaderko | wiaderko, wiadro, łopatka |
| dom | dom, domek, garaż |
| samochód | samochód, auto |
| drzewo | drzewo |
| flaga | flaga, maszt |

> Rodzina ma piknik nad jeziorem. Mężczyzna siedzi na kocu i czyta książkę, obok leżą jego sandały. Kobieta nalewa napój z termosu do kubka, obok stoi koszyk piknikowy i radio. Pies biegnie po trawie, a chłopiec puszcza latawiec. Dziewczynka buduje zamek z piasku, obok leży wiaderko i łopatka. Na pomoście mężczyzna łowi ryby, a po jeziorze płynie żaglówka. W tle jest dom z garażem, samochód, duże drzewo i maszt z flagą.

#### Refused Umbrella (10 jednostek)

| Jednostka | Słowa |
|---|---|
| matka | matka, mama, mamusia, kobieta, pani |
| chłopiec | chłopiec, chłopak, chłopczyk, syn, dziecko |
| deszcz | deszcz, padać, lać, ulewa, mżawka, kropić, burza |
| parasol | parasol, parasolka |
| odmowa | odmówić, odmawiać, odrzucić, odrzucać, nie chcieć |
| szkoła | szkoła |
| wyjście | iść, pójść, wyjść, wychodzić, wyruszyć |
| przemoknięcie | mokry, przemoknąć, zmoknąć, przemoczyć, ociekać |
| powrót | wrócić, wracać, przybiec, biec |
| złość matki | zły, zdenerwować, złościć, gniewać, niezadowolony |

> Mama mówi synowi, że będzie padać, i daje mu parasol. Chłopiec nie chce wziąć parasola i idzie do szkoły bez niego. Zaczyna padać deszcz i chłopiec cały przemaka. Wraca biegiem do domu. Mama jest zła. Chłopiec bierze parasol i znowu idzie do szkoły.

#### Cat Rescue (14 jednostek)

| Jednostka | Słowa |
|---|---|
| dziewczynka | dziewczynka, dziewczyna, córka, dziecko |
| rower | rower, rowerek, trójkołowiec |
| kot | kot, kotek, kicia |
| drzewo | drzewo, gałąź, konar |
| pies | pies, piesek |
| szczekanie | szczekać, ujadać |
| mężczyzna | mężczyzna, pan, tata, ojciec, sąsiad |
| wspinanie | wspiąć, wspinać, wejść, wleźć, wdrapać |
| ratowanie | ratować, uratować, ściągnąć, zdjąć, pomóc |
| drabina | drabina |
| utknięcie | utknąć, zejść, zostać, uwięznąć |
| wezwanie | zadzwonić, wezwać, wołać |
| straż pożarna | straż, strażak, wóz strażacki |
| ptak | ptak, ptaszek |

> Kot wszedł na drzewo, bo gonił go pies, który teraz szczeka pod drzewem. Dziewczynka stoi przy swoim rowerku i patrzy na kota. Mężczyzna wspiął się na drzewo, żeby uratować kota, ale drabina upadła i sam utknął na gałęzi. Ktoś zadzwonił po straż pożarną. Strażacy biegną z drabiną, żeby ich zdjąć. Na drzewie siedzi też ptak.

---

## Źródła
- Budkowska M. (2021). Fluencja słowna w ocenie logopedycznej. Badania porównawcze w grupie osób młodych i osób w wieku senioralnym. *Logopaedica Lodziensia*, 5, 9–23. [doi:10.18778/2544-7238.05.01](https://doi.org/10.18778/2544-7238.05.01)
- Gliwa R. (2019). Fluencja słowna w zakresie wybranych kategorii nazw własnych i pospolitych w przebiegu otępienia w chorobie Alzheimera. *Polonica*, 39, 45–70. [doi:10.17651/POLON.39.3](https://doi.org/10.17651/POLON.39.3)
- AphasiaBank (2021). *AphasiaBank Protocol Description*. TalkBank. [PDF](https://talkbank.org/aphasia/protocol/english/materials-aphasia/description.pdf)
- Richardson J.D., Dalton S.G. (2016). Main concepts for three different discourse tasks in a large non-clinical sample. *Aphasiology*, 30(1), 45–73. Listy: [AphasiaBank Main Concepts](https://talkbank.org/aphasia/discourse/MainConcepts/)
- Ponichtera-Kasprzykowska M., Sobów T., Kaźmierski J. (2019). Warianty testu fluencji słownej w diagnostyce otępień – czy wybór liter ma znaczenie? *Psychiatria i Psychologia Kliniczna*, 19(2), 149–157. [doi:10.15557/PiPK.2019.0015](https://doi.org/10.15557/PiPK.2019.0015)
