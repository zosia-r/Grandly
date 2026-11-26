# Etyka i ochrona danych


## TL;DR
- Nagrywamy konkretne zadania, a **nie rozmowy**, przez co minimalizujemy przechowywanie prywatnych treści.
- Jedna zgoda na moduł przetwarzania głosu: nagrywanie, analiza, przechowywanie wyników i udostępnianie ich opiekunowi.
- Audio i transkrypt kasujemy po przetworzeniu nagrania.
- Dajemy sygnał, nie diagnozę.
- Moduł opcjonalny, tylko dla seniora połączonego z opiekunem.

## 2. Zgoda
- Jedna zgoda na cały moduł głosu: nagrywanie, analizę, przechowywanie wyników i udostępnianie ich opiekunowi. Tekst niżej.
- Moduł jest **opcjonalny**. Bez zgody reszta aplikacji działa normalnie.
- Zgoda czytana też głosem - wytyczne WCAG.
- **Zgoda wygasa po pół roku** (i po każdej istotnej zmianie tekstu). Wygasła zgoda działa jak brak zgody: nowe ćwiczenia są zablokowane, a aplikacja prosi o zgodę jeszcze raz. Dotychczasowe wyniki i norma zostają do ponownej zgody.
- Proste wycofanie zgody - usuwamy wszystkie nagrania i wyniki. Zostaje tylko zapis o zgodzie i jej wycofaniu.

## 3. Przechowywanie danych

| Dane | Miejsce przechowywania | Sposób przechowywania |
|---|---|---|
| Surowe audio (telefon) | prywatny katalog aplikacji | Usuwamy po udanym wysłaniu. |
| Surowe audio (serwer) | Azure Blob Storage, region UE | Usuwamy po przetworzeniu nagrania. |
| Transkrypt | Tylko na naszym serwerze (voice-worker), nie trafia do chmury | Usuwamy zaraz po wyliczeniu cech. Zostają tylko liczniki w cechach. |
| Cechy akustyczne i językowe | PostgreSQL, schemat `voice` | Trzymamy (norma osobista), pod ID bez imienia |
| Wynik / trend / wskaźniki | PostgreSQL, schemat `voice` | Trzymamy, widzi opiekun w panelu |
| Metadane | PostgreSQL, schemat `voice` | Trzymamy: data, wariant zadania, jakość nagrania. |
| Zgoda | PostgreSQL, schemat `voice` | Trzymamy historię (data, wersja tekstu, data wygaśnięcia, data wycofania). |

- **Wycofanie zgody** → usuwamy sesje, nagrania, cechy, wyniki i normę seniora oraz jego pliki z Azure Blob Storage. Historia zgody zostaje (z datą wycofania).
- **Usunięcie konta** → usuwamy wszystkie dane seniora ze schematu `voice` (cascade), łącznie z historią zgód, i jego pliki z Azure Blob Storage.
- **Wygaśnięcie zgody** → niczego nie usuwamy, dane czekają na ponowną zgodę.

## 4. Etyka modelu
- **Fałszywy alarm = realna szkoda**. Nie wysyłamy alertów ani powiadomień, opiekun widzi wyniki tylko po wejściu do panelu. Zmianę pokazujemy dopiero przy utrzymującym się odchyleniu (3 kolejne sesje), nie po jednej sesji.
- **Opis w panelu bez etykiet** (żadnego „MCI”, „demencja”). Przykład: „Zauważyliśmy zmiany w ćwiczeniach. Mogą wynikać ze zmęczenia, snu, leków czy nastroju. Warto porozmawiać z lekarzem.”
- **Wskaźniki dla opiekuna w zrozumiałej formie** – względem normy seniora („jak zwykle” / „ostatnio trochę niżej niż zwykle”).
- **Prawdopodobieństwa z modelu opiekun nie widzi.** Wynik modelu pokazujemy jako „ogólny wskaźnik sprawności” (0–100, więcej = lepiej), tylko względem normy seniora, z wyraźnym opisem, że to nie diagnoza (`caregiver_indicators.md`). Model nie był sprawdzany na polskiej mowie, dlatego nie ma progów ani skali ryzyka.
- **Kontrola jakości nagrań.** Szum, za cicho - wyraźny sygnał, a nie gorsze wyniki.
- **Przejrzystość.** Senior wie, że ćwiczenie służy też analizie.
- **Nie trenujemy** modelu dalej na danych użytkowników.

## 5. Tekst zgody dla seniora

> **Ćwiczenia głosowe – zgoda**
>
> Raz w tygodniu aplikacja poprosi Panią/Pana o krótkie ćwiczenie, na przykład:
> wymienienie jak najwięcej zwierząt w minutę albo opisanie obrazka.
>
> **Co robimy z nagraniem?**
> - Nagrywamy tylko ćwiczenie, nie Pani/Pana rozmowy.
> - Nagranie trafia na chwilę na zabezpieczony serwer.
> - Komputer sprawdza w nagraniu m.in. tempo mówienia, przerwy i liczbę słów.
> - Nagranie i jego zapis tekstowy usuwamy zaraz po sprawdzeniu. Zostają tylko wyniki ćwiczeń.
> - Wyniki porównujemy z Pani/Pana wcześniejszymi ćwiczeniami.
>
> **Kto widzi wyniki?**
> - Pani/Pana opiekun w aplikacji. Widzi wyniki ćwiczeń i to, jak zmieniają się w czasie.
>
> **Ważne**
> - To **nie jest badanie lekarskie** i nie stawia diagnozy. Zmiany w wynikach mogą mieć
>   wiele zwykłych przyczyn, np. zmęczenie, gorszy sen albo leki.
>   W razie wątpliwości warto porozmawiać z lekarzem.
> - Ćwiczenia są **dobrowolne**. Bez nich aplikacja działa tak samo.
> - Zgoda jest ważna **pół roku**. Potem zapytamy Panią/Pana o nią jeszcze raz.
>   Do tego czasu zachowamy wyniki ćwiczeń.
> - W każdej chwili może Pani/Pan **wycofać zgodę** w Ustawieniach.
>   Wtedy usuniemy wszystkie nagrania i wyniki ćwiczeń.
> - Może Pani/Pan też poprosić o wgląd w swoje dane lub ich usunięcie.
>
> ☐ **Zgadzam się** na nagrywanie i analizę ćwiczeń głosowych, przechowywanie
> ich wyników oraz udostępnianie ich mojemu opiekunowi w aplikacji.
>
> [ Zgadzam się ]   [ Nie teraz ]


- Przycisk „Zgadzam się” nieaktywny, dopóki nie zaznaczy się checkboxa. „Nie teraz” musi być tak samo widoczny.
- Przycisk „Przeczytaj na głos” (TTS) nad tekstem.
- Zapisujemy w bazie: datę zgody, wersję tekstu zgody, datę wygaśnięcia (data zgody + 6 mies.), datę wycofania.
