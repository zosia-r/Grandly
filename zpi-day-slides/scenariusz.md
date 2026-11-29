# Grandly — scenariusz prezentacji (cel: ~4:00, limit 5:00)

**Podział:**
- **Osoba 1:** biznes i problem, slajdy 1–3, ok. 1:10
- **Osoba 2:** produkt i demo, slajdy 4–5, ok. 1:35
- **Osoba 3:** technologia i domknięcie, slajdy 6–8, ok. 1:05

Tempo to ok. 130 słów na minutę. Każdy blok ma ~5 s zapasu na przejście i przekazanie głosu.
`[KLIK]` oznacza jedno kliknięcie w prezentacji.

---

## OSOBA 1 — Problem (0:00 – 1:10)

### Slajd 1 · Grandly (0:00 – 0:12)
> Czy wiecie, że zmiany w mózgu związane z chorobą Alzheimera mogą zaczynać się nawet dwadzieścia
 lat przed pierwszymi objawami? Jesteśmy zespołem Grandly i chcemy, żeby ten czas przestał
  być stracony.

`[KLIK]` → slajd 2

### Slajd 2 · Problemy z diagnozą (0:12 – 0:38)
*Widać kartę „~20 lat”.*
> Przez te dwie dekady na zewnątrz nie widać prawie nic. Dlatego warto szukać subtelnych sygnałów
 wcześniej, zanim problemy z pamięcią staną się oczywiste.

`[KLIK]` → karta „~3,5 roku”
> A nawet gdy objawy już się pojawią, do diagnozy mija średnio trzy i pół roku.
 W Polsce wiele osób nie dostaje jej wcale: Najwyższa Izba Kontroli sprawdziła dokumentację dwustu
  trzydziestu pacjentów po 75. roku zycia i żaden nie miał wstępnej oceny geriatrycznej.

`[KLIK]` → slajd 3

### Slajd 3 · Gdzie jest problem? (0:38 – 1:10)
*Widać tylko tytuł. Krótka pauza po każdym kliknięciu, wzrok na salę.*
> W praktyce rodziny zderzają się z trzema barierami.

`[KLIK]` → karta 1
> Po pierwsze: późne wykrycie. Zmiany zauważa się, gdy są już zaawansowane.

`[KLIK]` → karta 2
> Po drugie: brak dostępności. Smartfony mają małe przyciski, gesty i ukryte ustawienia.

`[KLIK]` → karta 3
> Po trzecie: brak zdalnej pomocy. Co trzecia osoba po siedemdziesiątce piątce mieszka sama. Babcia coś źle kliknie, a rodzina z daleka nie może tego poprawić.

`[KLIK]` → pasek na dole
> Brakuje jednego systemu, który to połączy. I właśnie to zbudowałyśmy.

`[KLIK]` → slajd 4 · *przekazanie głosu Osobie 2*

---

## OSOBA 2 — Produkt i demo (1:05 – 2:40)

### Slajd 4 · Połączenie seniora z opiekunem (1:05 – 1:25)
*Senior, opiekun i górna strzałka pojawiają się same.*
> Grandly łączy seniora z opiekunem. Przypomnienia i wydarzenia może tworzyć każda ze stron. Senior odhacza je jednym dotknięciem, a opiekun od razu to widzi.

`[KLIK]` → dolna strzałka
> W drugą stronę płyną alerty: SOS albo pominięte leki trafiają do opiekuna jako powiadomienie push. Zobaczmy, jak to wygląda.

`[KLIK]` → slajd 5

### Slajd 5 · Demo (1:25 – 2:40, film 1:11)
`[KLIK]` → start filmu. *Mów pod obraz. Jeśli rozdział zmieni się wcześniej, skróć zdanie i nie nadrabiaj.*

**01 · Senior w centrum (0:00)**
> To ekran seniora: duże przyciski, prosty język, tylko to, co potrzebne na dziś. Nie ma gestów ani ukrytych menu.

**02 · Przypomnienia i opieka (0:08, najdłuższy, ok. 23 s)**
> Tu opiekun w panelu webowym dodaje przypomnienie o leku. Po chwili pojawia się ono u seniora, a po odhaczeniu opiekun widzi potwierdzenie.

**03 · Moduł ML, ćwiczenia głosowe (0:31)**
> Senior regularnie wykonuje krótkie ćwiczenia głosowe, na przykład opisuje obrazek. Na tej podstawie śledzimy zmiany w mowie. Więcej opowie za chwilę [imię Osoby 3].

**04 · Tryb SOS (0:43)**
> W razie kłopotu jeden przycisk SOS od razu powiadamia opiekuna.

**05 · Kartki od AI (0:59)**
> Na koniec coś dla relacji: kartki generowane przez AI, którymi senior może się podzielić z bliskimi.

*Po filmie:* `[KLIK]` → slajd 6 · *przekazanie głosu Osobie 3*

---

## OSOBA 3 — Technologia i domknięcie (2:40 – 3:50)

### Slajd 6 · Analiza głosu (2:40 – 3:05)
*Schemat rysuje się sam, ok. 3 s. Mów od razu.*
> Jak działa analiza mowy? Senior wykonuje trzy krótkie zadania głosowe. Z nagrań wyciągamy trzy grupy cech: co mówi, czyli tekst, jak mówi, czyli tempo i pauzy, oraz parametry samego głosu. Skalujemy je względem płci, trzy modele MLP oceniają każdą grupę, a meta-model łączy wyniki.

`[KLIK]` → pasek PROCESS-2
> Model wytrenowałyśmy na zbiorze PROCESS-2: czterystu mówców i tysiąc dwieście nagrań.

`[KLIK]` → slajd 7

### Slajd 7 · Wyniki (3:05 – 3:35)
> Model osiąga 0,81 AUC. Ważne zastrzeżenie: Grandly nie diagnozuje Alzheimera. Śledzi trend w mowie względem osobistego punktu odniesienia seniora i sygnalizuje, kiedy warto porozmawiać z lekarzem.

`[KLIK]` → Prywatność
> Nagrania usuwamy zaraz po analizie, a zgodę można wycofać w każdej chwili.

`[KLIK]` → Jeden system
> Całość to jeden system: aplikacja na Androida działająca offline, panel webowy opiekuna z powiadomieniami push i backend w FastAPI.

`[KLIK]` → slajd 8

### Slajd 8 · Dziękujemy (3:35 – 3:50)
> Grandly daje seniorom niezależność, a rodzinom spokój. Dziękujemy!

*Wszystkie trzy osoby razem z przodu. Całość ok. 3:55, zapas do limitu 5:00 to ok. 1 minuta.*

---

## Gdyby zabrakło czasu, skróć w tej kolejności
1. Slajd 2: wytnij zdanie o kontroli NIK (zostaw samo „trzy i pół roku”).
2. Demo: przy rozdziale 05 powiedz tylko „…i kartki od AI dla bliskich”.
3. Slajd 7: połącz Prywatność i Jeden system w jedno zdanie.

---

## Źródła liczb (na wypadek pytań jury)

| Liczba w scenariuszu | Źródło | Co dokładnie mówi |
|---|---|---|
| 230 pacjentów 75+, żaden bez wstępnej oceny geriatrycznej | [NIK, kontrola opieki nad osobami starszymi z chorobami neurodegeneracyjnymi](https://www.nik.gov.pl/aktualnosci/osoby-starsze-z-chorobami-neurodegeneracyjnymi-wciaz-bez-kompleksowej-opieki.html) (lata 2022–2024) | Kontrola dokumentacji w 3 placówkach POZ. Lekarze rzadko oceniali funkcje poznawcze pacjentów 60+ i nie używali standaryzowanych testów. To próba z kontroli, a nie odsetek dla całej Polski. |
| Co trzecia osoba 75+ mieszka sama | [CBOS, „Sytuacja społeczno-ekonomiczna seniorów” (2019)](https://www.cbos.pl/SPISKOM.POL/2019/K_129_19.PDF) | Ok. 1/5 osób 60+ mieszka samotnie: 15% w grupie 60–64 i ponad dwa razy więcej wśród 75+. „Co trzecia” to ostrożne zaokrąglenie w dół. |

**Czego nie używamy:**
- **„Ponad połowa / 60% osób z demencją bez diagnozy”:** nie ma rzetelnego źródła dla Polski. Krąży w sieci bez wskazania raportu.
- **„Ponad 1/3 seniorów samotnych”:** nie znaleźliśmy źródła z dokładnie taką liczbą.
- **Globalnie:** World Alzheimer Report 2011 szacował, że ok. 3/4 osób z demencją na świecie nie ma diagnozy, ale to dane sprzed 15 lat.
