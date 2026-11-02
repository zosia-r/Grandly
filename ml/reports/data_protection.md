# Etyka i ochrona danych


## TL;DR
- Nagrywamy konkretne zadania, a **nie rozmowy**, przez co minimalizujemy przechowywanie prywatnych treści.
- Jedna zgoda na moduł przetwarzania głosu: nagrywanie, analiza, przechowywanie wyników i udostępnianie ich opiekunowi.
- Audio kasujemy po wyciągnięciu cech.
- Dajemy sygnał, nie diagnozę.
- Moduł opcjonalny, tylko dla seniora połączonego z opiekunem.

## 2. Zgoda
- Jedna zgoda na cały moduł głosu: nagrywanie, analizę, przechowywanie wyników i udostępnianie ich opiekunowi. Tekst niżej (§7).
- Moduł jest **opcjonalny**. Bez zgody reszta aplikacji działa normalnie.
- Zgoda czytana też głosem - wytyczne WCAG.
- Zgoda odnawiana co 6 mies. i po każdej istotnej zmianie.
- Proste wycofanie zgody - usuwamy wszystkie dane.

## 3. Przechowywanie danych

| Dane | Przechowywanie |
|---|---|
| Surowe audio | Usuwamy od razu po ekstrakcji cech. |
| Transkrypt | Usuwamy od razu po ekstrakcji cech. |
| Cechy akustyczne | Trzymamy (norma osobista), pod ID bez imienia |
| Wynik / trend | Trzymamy, widzi opiekun |
| Metadane | Trzymamy: data, wariant zadania, jakość nagrania. |

## 6. Etyka modelu
- **Fałszywy alarm = realna szkoda**. Alert tylko przy utrzymującym się odchyleniu, nie po jednej sesji.
- **Komunikat bez etykiet** (żadnego „MCI”, „demencja”). Przykład: „Zauważyliśmy zmiany w ćwiczeniach. Mogą wynikać ze zmęczenia, snu, leków czy nastroju. Warto porozmawiać z lekarzem.”
- **Kontrola jakości nagrań.** Szum, za cicho - wyraźny sygnał, a nie gorsze wyniki.
- **Przejrzystość.** Senior wie, że ćwiczenie służy też analizie.
- **Nie trenujemy** modelu dalej na danych użytkowników.

## 7. Tekst zgody dla seniora

> **Ćwiczenia głosowe – zgoda**
>
> Raz na jakiś czas aplikacja poprosi Panią/Pana o krótkie ćwiczenie, na przykład:
> wymienienie jak najwięcej zwierząt w minutę albo opisanie obrazka.
>
> **Co robimy z nagraniem?**
> - Nagrywamy tylko ćwiczenie, nie Pani/Pana rozmowy.
> - Komputer sprawdza w nagraniu m.in. tempo mówienia, przerwy i liczbę słów.
> - Nagranie usuwamy w ciągu **X** dni. Zostają tylko wyniki ćwiczeń.
> - Wyniki porównujemy z Pani/Pana wcześniejszymi ćwiczeniami.
>
> **Kto widzi wyniki?**
> - Pani/Pana opiekun w aplikacji. Dostanie informację, jeśli wyniki wyraźnie się zmienią.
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