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
> Czy wiecie, ilu seniorów w Polsce mieszka zupełnie samych? Jesteśmy zespołem Grandly
 i chcemy, żeby nikt z nich nie był zdany tylko na siebie.

`[KLIK]` → slajd 2

### Slajd 2 · Seniorzy mieszkają sami (0:12 – 0:38)
*Widać kartę „~1,3 mln”.*
> Według GUS blisko 1,3 miliona gospodarstw domowych w Polsce tworzy
 wyłącznie jedna osoba po sześćdziesiątym piątym roku życia.

`[KLIK]` → karta „1 na 4” (cztery ludziki, jeden się zabarwia)
> To co czwarte gospodarstwo, w którym mieszka senior. Na co dzień nikt obok nie zauważy
 pierwszych zmian w pamięci i nikt nie pomoże, gdy telefon okaże się za trudny.

`[KLIK]` → slajd 3

### Slajd 3 · Co oznacza mieszkanie w pojedynkę? (0:38 – 1:10)
*Widać tytuł i pierwszą kartę. Krótka pauza po każdym kliknięciu, wzrok na salę.*
> Co w praktyce oznacza mieszkanie w pojedynkę? Widzimy trzy bariery.
> Po pierwsze: brak dostępności. Smartfony mają małe przyciski, gesty i ukryte ustawienia.

`[KLIK]` → karta 2
> Po drugie: brak bieżącej obserwacji. Gdy senior mieszka sam, nikt na co dzień nie zauważa niepokojących zmian w jego funkcjonowaniu.

`[KLIK]` → karta 3
> Po trzecie: brak zdalnego wsparcia. Kiedy obsługa telefonu sprawia trudność, rodzina nie może zdalnie ustawić przypomnień ani planu dnia.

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

### Slajd 5 · Demo (1:25 – 2:40)
`[KLIK]` → start filmu. *Mów pod obraz. Jeśli rozdział zmieni się wcześniej, skróć zdanie i nie nadrabiaj.*

**01 · Senior w centrum**
> To ekran seniora: duże przyciski, prosty język, tylko to, co potrzebne na dziś. Nie ma gestów ani ukrytych menu.

**02 · Tryb SOS**
> W razie kłopotu jeden przycisk SOS od razu powiadamia opiekuna.

**03 · Przypomnienia i opieka**
> Tu opiekun w panelu webowym dodaje przypomnienie o leku. Po chwili pojawia się ono u seniora, a po odhaczeniu opiekun widzi potwierdzenie.

**04 · Kartki od AI**
> Coś dla relacji: kartki generowane przez AI, którymi senior może się podzielić z bliskimi.

**05 · Moduł ML, ćwiczenia głosowe**
> Na koniec ćwiczenia głosowe: senior regularnie wykonuje krótkie zadania, na przykład opisuje obrazek. Na tej podstawie śledzimy zmiany w mowie. Więcej opowie za chwilę [imię Osoby 3].

*Po filmie:* `[KLIK]` → slajd 6 · *przekazanie głosu Osobie 3*

---

## OSOBA 3 — Technologia i domknięcie (2:40 – 3:50)

### Slajd 6 · Analiza głosu (2:40 – 3:05)
*Schemat rysuje się sam, ok. 3,5 s, potem płynie przez niego kropla. Mów od razu.*
> Jak działa analiza mowy? Senior wykonuje trzy krótkie zadania głosowe. Z nagrań wyciągamy trzy grupy cech: co mówi, czyli tekst, jak mówi, czyli tempo i pauzy, oraz parametry samego głosu. Trzy modele MLP oceniają każdą grupę, a meta-model łączy wyniki.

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
1. Slajd 2: przy karcie „1 na 4” powiedz tylko „to co czwarte gospodarstwo z seniorem”.
2. Demo: przy rozdziale 04 powiedz tylko „…i kartki od AI dla bliskich”.
3. Slajd 7: połącz Prywatność i Jeden system w jedno zdanie.

---

## Źródła liczb (na wypadek pytań jury)

| Liczba w scenariuszu | Źródło | Co dokładnie mówi |
|---|---|---|
| ~1,3 mln (dokładnie 1 285,6 tys.) gospodarstw jednoosobowych tworzonych wyłącznie przez osobę 65+ | [GUS, „Starzenie się ludności Polski w świetle wyników NSP 2021”](https://stat.gov.pl/files/gfx/portalinformacyjny/pl/defaultaktualnosci/6536/3/1/1/starzenie_sie_ludnosci_polski_nsp_2021.pdf) | Dane z Narodowego Spisu Powszechnego 2021. |
| „1 na 4”: co czwarte gospodarstwo z osobą 65+ to jednoosobowe gospodarstwo 65+ | [GUS, „Starzenie się ludności Polski w świetle wyników NSP 2021”](https://stat.gov.pl/files/gfx/portalinformacyjny/pl/defaultaktualnosci/6536/3/1/1/starzenie_sie_ludnosci_polski_nsp_2021.pdf) | 1 285,6 tys. / 5 148,8 tys. gospodarstw z co najmniej jedną osobą 65+ ≈ 24,97%. |

**Czego nie używamy:**
- **„Ponad połowa / 60% osób z demencją bez diagnozy”:** nie ma rzetelnego źródła dla Polski. Krąży w sieci bez wskazania raportu.
- **„Ponad 1/3 seniorów samotnych”:** nie znaleźliśmy źródła z dokładnie taką liczbą.
- **Globalnie:** World Alzheimer Report 2011 szacował, że ok. 3/4 osób z demencją na świecie nie ma diagnozy, ale to dane sprzed 15 lat.
