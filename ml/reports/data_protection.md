# Etyka i ochrona danych


## TL;DR
- Nagrywamy konkretne zadania, a **nie rozmowy**, przez co minimalizujemy przechowywanie prywatnych treści.
- Jedna zgoda na moduł przetwarzania głosu: nagrywanie, analiza, przechowywanie wyników i udostępnianie ich opiekunowi.
- Audio i transkrypt kasujemy po przetworzeniu nagrania.
- Dajemy sygnał, nie diagnozę.
- Moduł opcjonalny, tylko dla seniora połączonego z opiekunem.

## 2. Zgoda
- Jedna zgoda na cały moduł głosu: nagrywanie, analizę, przechowywanie wyników i udostępnianie ich opiekunowi. Tekst niżej (§7).
- Moduł jest **opcjonalny**. Bez zgody reszta aplikacji działa normalnie.
- Zgoda czytana też głosem - wytyczne WCAG.
- Zgoda odnawiana co 6 mies. i po każdej istotnej zmianie.
- Proste wycofanie zgody - usuwamy wszystkie dane.

## 3. Przechowywanie danych

| Dane | Miejsce przechowywania | Sposób przechowywania |
|---|---|---|
| Surowe audio (telefon) | prywatny katalog aplikacji | Usuwamy po udanym wysłaniu. |
| Surowe audio (serwer) | Firebase Storage, region UE | Usuwamy po przetworzeniu nagrania. |
| Transkrypt | Firebase Storage, obok audio | Usuwamy po przetworzeniu nagrania. Zostają tylko liczniki w cechach. |
| Cechy akustyczne i językowe | PostgreSQL, schemat `voice` | Trzymamy (norma osobista), pod ID bez imienia |
| Wynik / trend / wskaźniki | PostgreSQL, schemat `voice` | Trzymamy, widzi opiekun |
| Metadane | PostgreSQL, schemat `voice` | Trzymamy: data, wariant zadania, jakość nagrania. |
| Zgoda | PostgreSQL, schemat `voice` | Trzymamy historię (data, wersja tekstu, data wycofania). |

- Wycofanie zgody lub usunięcie konta → usuwamy dane seniora ze schematu `voice` (cascade) i jego pliki z Firebase Storage.

## 4. Etyka modelu
- **Fałszywy alarm = realna szkoda**. Alert tylko przy utrzymującym się odchyleniu, nie po jednej sesji.
- **Komunikat bez etykiet** (żadnego „MCI”, „demencja”). Przykład: „Zauważyliśmy zmiany w ćwiczeniach. Mogą wynikać ze zmęczenia, snu, leków czy nastroju. Warto porozmawiać z lekarzem.”
- **Wskaźniki dla opiekuna w zrozumiałej formie** – względem normy seniora („jak zwykle” / „poniżej zwykłego poziomu”), nie jako surowe liczby.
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
> - Pani/Pana opiekun w aplikacji. Widzi wyniki ćwiczeń i dostanie informację, jeśli wyraźnie się zmienią.
>
> **Ważne**
> - To **nie jest badanie lekarskie** i nie stawia diagnozy. Zmiany w wynikach mogą mieć
>   wiele zwykłych przyczyn, np. zmęczenie, gorszy sen albo leki.
>   W razie wątpliwości warto porozmawiać z lekarzem.
> - Ćwiczenia są **dobrowolne**. Bez nich aplikacja działa tak samo.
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
- Zapisujemy w bazie: datę zgody, wersję tekstu zgody, datę wycofania.
