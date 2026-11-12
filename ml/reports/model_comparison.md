# Porównanie przetestowanych metod – moduł analizy głosu

> Źródło liczb: `ml/results/05_cv_results.csv` (311 konfiguracji, stan na 2026-11-09; ASR z promptem w wersji 1.1, czyli z filtrem wycieku promptu).
> Notebooki: `ml/notebooks/05_models.ipynb` (modele), `ml/notebooks/03b_verbatim_prompt.ipynb` (ASR z dosłownym promptem).
> Wszystkie wyniki pochodzą z walidacji krzyżowej na zbiorze TRAIN (320 osób). Zbioru TEST jeszcze nie ruszaliśmy.

## TL;DR

- **Najwięcej mówi tekst, czyli co ktoś mówi.** Nasze cechy z transkryptu ASR dają AUC około **0.77**, a z dosłownym promptem Whispera **0.78**. Audio samo w sobie daje **0.60–0.70**.
- **Dosłowny prompt Whispera to najtańsza poprawa w całym projekcie.**
  - Whisper zaczyna zapisywać *yyy*, powtórzenia i urwane słowa.
  - WER spada z 0.194 do 0.165.
  - Modele na cechach poprawiają się w 23 z 30 par (MLP: 0.762 → 0.784).
  - Do wdrożenia wystarczą prompt i filtr wycieku promptu w workerze.
- **Najlepiej wypadają transformery na ręcznych transkryptach** (XLM-R 0.82). Na transkryptach z Whispera, także z promptem, spadają jednak do około 0.69, czyli poniżej naszych prostych cech. W aplikacji ręcznych transkryptów nie będzie, więc tę przewagę traktujemy jako punkt odniesienia, a nie realną opcję.
- **Z cech akustycznych najwięcej daje czas mówienia (A2)**, czyli pauzy i tempo: 0.70. eGeMAPS (A1) daje 0.64, a ComParE 0.62. Mniejszy zestaw okazał się lepszy od sześć razy większego.
- **Dołożenie audio do tekstu prawie nic nie zmienia.** Wszystkie warianty mieszczą się w przedziale ±0.01 AUC, czyli w granicach szumu.
- **Normalizacja po płci kosztuje około 0.01 AUC**, ale wyraźnie zmniejsza liczbę fałszywych alarmów u zdrowych mężczyzn. Przyjęliśmy ją w modelu końcowym.
- **Model wybrany (potwierdzony w CV):** MLP z normalizacją po płci, fuzja *mstack* tekstu z ASR z dosłownym promptem, cech czasowych (też z promptem) i eGeMAPS uśrednionego po zadaniach. AUC wynosi **0.780 ± 0.059**. Bez promptu było 0.768. Zostaje już tylko jednorazowa ocena na TEST.

---

## 1. Jak czytać liczby

- **ROC-AUC** to główna metryka.
  - 0.5 oznacza zgadywanie, 1.0 idealne rozdzielenie.
  - Mierzy, jak dobrze model **porządkuje** osoby od najmniej do najbardziej zagrożonych, niezależnie od progu decyzji.
  - W aplikacji patrzymy na zmiany wyniku w czasie, więc właśnie ta zdolność jest dla nas najważniejsza.
- **sens@spec85** odpowiada na pytanie: jaki odsetek chorych złapiemy, jeśli dopuścimy fałszywy alarm u 15% zdrowych?
- **spec_gap** to różnica specificity między kobietami a mężczyznami.
  - Wartość dodatnia oznacza, że model częściej fałszywie alarmuje u zdrowych mężczyzn.
  - Chcemy, żeby była bliska zeru.
- **Walidacja:** 5 foldów × 5 seedów daje 25 ocen na model. Hiperparametry stroiliśmy wewnątrz każdego foldu, więc nie ma przecieku.
- **Szum:** odchylenie standardowe AUC między foldami wynosi około 0.05, a błąd standardowy średniej około 0.01.
  - **Różnice poniżej 0.01–0.02 AUC traktujemy jako remis.**
  - Wiele porównań poniżej to właśnie remisy i tak je opisujemy.
- **Punkty odniesienia:**
  - klasyfikator zawsze wskazujący „zdrowy”: AUC 0.50;
  - model na samym wieku i płci: AUC **0.496**.
  - Dobra wiadomość: same dane demograficzne nic nie przewidują, więc modele faktycznie uczą się czegoś z mowy.

---

## 2. Ranking ogólny

Najlepszy wariant z każdej rodziny (AUC ze średniej z 25 foldów):

| Podejście | Najlepszy wariant | AUC | sens@spec85 | spec_gap |
|---|---|---|---|---|
| Transformer, tekst ręczny | XLM-R, średnia z 3 zadań | **0.816** | 0.57 | 0.09 |
| Transformer, tekst ręczny | DistilBERT | 0.807 | 0.58 | 0.05 |
| Transformer, tekst ręczny | RoBERTa | 0.786 | 0.52 | −0.01 |
| **Cechy T1, ASR z dosłownym promptem** | MLP, mean | **0.786** | 0.55 | 0.19 |
| T1 ASR z promptem + timing + eGeMAPS uśr. | MLP, gender, mstack (**wybrany**) | 0.780 | 0.56 | 0.20 |
| **Cechy T1, tekst z ASR** (bez promptu) | MLP, mean | **0.772** | 0.54 | 0.19 |
| T1 ASR + timing + eGeMAPS uśr. | MLP, gender, mstack (poprzednio wybrany) | 0.768 | 0.53 | 0.14 |
| T1 ASR + A1+A2 | SVM, stack | 0.766 | 0.53 | 0.33 |
| T1 ASR + ComParE | SVM, mean | 0.763 | 0.55 | 0.23 |
| Cechy T1, tekst ręczny | SVM, mean | 0.757 | 0.56 | 0.18 |
| **Timing (A2)** | LR, mean | **0.698** | 0.35 | 0.21 |
| Transformer, tekst z ASR | XLM-R | 0.688 | 0.32 | 0.08 |
| Transformer, ASR z promptem | XLM-R | 0.686 | 0.42 | 0.01 |
| A1+A2 razem | LR, mean | 0.660 | 0.35 | 0.27 |
| **eGeMAPS (A1)** | MLP, mean | **0.641** | 0.31 | 0.22 |
| **ComParE** | LR, mean | **0.617** | 0.30 | 0.22 |
| Wiek + płeć | LR | 0.496 | 0.14 | – |

**Co z tego wynika:** wyraźnie widać trzy poziomy.
1. **Tekst: 0.75–0.82.**
2. **Rytm mowy: około 0.70.**
3. **Barwa i jakość głosu: 0.60–0.65.**

Wszystkie fuzje tekstu z audio lądują w tym samym miejscu co sam tekst.

---

## 3. Podejścia – wady i zalety

### 3.1 Cechy z transkryptu (T1)
Co liczymy:
- **fluencja (SFT, PFT):** poprawne słowa, powtórzenia, klastry semantyczne;
- **opis obrazka (CTD):** jednostki informacyjne, MATTR, zaimki, wypełniacze.

**Zalety**
- Najlepszy realny wynik: 0.77 na tekście z Whispera i 0.78 z dosłownym promptem.
- Każdą cechę da się wytłumaczyć, np. „mniej poprawnych słów w minutę”. Przydaje się to w dashboardzie i przy rozmowie z lekarzem.
- Szybkie i tanie. Po transkrypcji nie potrzeba GPU.
- Przeniesienie na polski jest wykonalne: listy słów, polski WordNet (plWordNet) i wielojęzyczne embeddingi już mamy.

**Wady**
- Zależą od jakości ASR. WER jest najwyższy właśnie w zadaniach fluencji (SFT 0.29, PFT 0.34).
- Każda cecha to ręcznie napisana reguła, którą przy przejściu na polski trzeba przepisać i ponownie sprawdzić. Przykład: zaimki z taggera POS okazały się artefaktem i trzeba było to poprawić.
- Wyraźnie lepiej działają u kobiet niż u mężczyzn: AUC około 0.83 wobec 0.70–0.74.

### 3.2 eGeMAPS (A1) – 88 cech głosu
Wysokość, głośność, jitter, shimmer, formanty. openSMILE, ten sam zestaw co u autorów PROCESS-2.

**Zalety**
- **Niezależny od języka i od ASR.** Działa tak samo po polsku i nie psuje się przez błędy transkrypcji.
- Standard w literaturze, dobrze opisany, dość mały (88 cech).
- Nadaje się do normy osobistej: barwa głosu konkretnej osoby jest stabilna, więc jej zmiana może coś znaczyć.

**Wady**
- Słaby sam w sobie: 0.60–0.64, a na samym PFT bliski zgadywania.
- **Mocno koduje płeć.** Bez normalizacji spec_gap dochodzi do 0.34. Z normalizacją po płci luka prawie znika, ale AUC nie rośnie.
- Wrażliwy na mikrofon i otoczenie. W danych PROCESS-2 tego nie widać, w aplikacji będzie widać.
- Żaden z próbowanych zabiegów (k-best, PCA, uśrednienie po zadaniach) nie wycisnął z niego więcej niż +0.01–0.02 (szczegóły w §4.4).

### 3.3 Timing (A2) – 10 cech czasowych
Pauzy, odsetek ciszy, tempo mowy, z VAD i znaczników czasu ASR.

**Zalety**
- **Najlepsza modalność akustyczna:** 0.70, przy dziesięciu cechach.
- Niezależny od tego, *co* ktoś mówi, a tylko w małym stopniu od języka.
- Łatwy do wytłumaczenia: „więcej i dłuższych pauz”.

**Wady**
- Działa właściwie tylko na opisie obrazka (CTD 0.70; SFT 0.63, PFT 0.61). W zadaniach fluencji czas jest sztywny (60 s), więc pauzy znaczą co innego.
- Częściowo dubluje informację z tekstu (mniej słów = więcej ciszy). Dlatego po dołożeniu do T1 prawie nic nie wnosi.

### 3.4 ComParE – 6373 cechy
Ogromny zestaw z openSMILE, ten sam co w benchmarku PROCESS-2.

**Zalety**
- Pozwala porównać się wprost z autorami.
- Obejmuje praktycznie wszystko, co da się policzyć z sygnału.

**Wady**
- Przy 320 osobach i 6 tys. cech model głównie uczy się szumu. Wynik 0.62 jest gorszy od eGeMAPS.
- Wolny w ekstrakcji i w trenowaniu.
- Nieinterpretowalny.
- **Nie widzimy powodu, żeby go dalej rozwijać.**

### 3.5 Transformery (DistilBERT, RoBERTa, XLM-R)
Dotrenowanie całego modelu językowego na tekście, osobno dla każdego zadania, potem średnia.

**Zalety**
- **Najwyższe AUC w całym projekcie:** 0.82 na tekście ręcznym.
- Same z siebie mają małą lukę płci (spec_gap 0.05–0.09) bez żadnej normalizacji.
- XLM-R jest wielojęzyczny, więc ma realną drogę do polskiego.

**Wady**
- **Na tekście z ASR spadają o około 0.13 AUC (0.82 → 0.69)**, czyli poniżej prostych cech T1.
  - Najpierw podejrzewaliśmy, że winne jest „wygładzanie” mowy przez Whispera, czyli usuwanie wypełniaczy i powtórzeń. Dosłowny prompt to przywraca, a transformery i tak zostają na poziomie około 0.69 (XLM-R 0.686).
  - Wypełniacze nie tłumaczą więc straty. Jej źródłem są najpewniej pozostałe błędy rozpoznawania (WER bez wypełniaczy nadal około 0.13), na które transformer czytający cały tekst jest wrażliwszy niż cechy oparte na liczeniu.
- Wymagają GPU, a wyniki są niestabilne:
  - SD między foldami sięga 0.09 na pojedynczym zadaniu;
  - ponowne dotrenowanie na **identycznym** tekście zmieniło AUC nawet o 0.04 (RoBERTa, CTD), przez niedeterminizm GPU.
  - Różnic między transformerami poniżej około 0.03 nie interpretujemy.
- Czarna skrzynka: nie powiemy seniorowi ani lekarzowi, *dlaczego* wynik wzrósł.
- DistilBERT i RoBERTa są tylko angielskie.

### 3.6 Normalizacja po płci
Cechy skalujemy osobno dla kobiet i mężczyzn (mediana i IQR z treningu).

**Zalety**
- Zmniejsza fałszywe alarmy u zdrowych mężczyzn. Przykład: dla T1 ASR + A1+A2 (SVM) spec_gap spada z 0.34 do 0.10.
- Aplikacja i tak zna płeć seniora, więc nic nas to nie kosztuje we wdrożeniu.

**Wady**
- Kosztuje około 0.01 AUC (MLP na T1 ASR: 0.772 → 0.762).
- Nie poprawia samego rozróżniania u mężczyzn (AUC_M nadal około 0.70–0.74). Wyrównuje tylko próg.

### 3.7 Algorytmy: LR, SVM, MLP

| | Zalety | Wady |
|---|---|---|
| **LR** | najprostsza, stabilna, najlepsza na małych zestawach (timing 0.70) | gorzej wypada przy normalizacji po płci (0.75 vs 0.76) |
| **SVM** (RBF) | równa, zwykle w czołówce, najmniejsza luka płci po normalizacji | wolniejsza (kalibracja prawdopodobieństw) |
| **MLP** (1 warstwa, 50 neuronów) | najlepsza na T1 ASR i w fuzjach (0.77) | przeucza się na tekście ręcznym (0.73 vs SVM 0.76) i na PCA; najwolniejsza w stackingu |

**Werdykt:** różnice między algorytmami rzadko przekraczają 0.01–0.02. Znacznie ważniejszy jest wybór cech niż algorytmu.

### 3.8 Sposoby łączenia zadań i modalności
- **mean:** średnia prawdopodobieństw modeli z poszczególnych zadań. Najprostsza i działa, gdy senior nagrał tylko 1–2 zadania.
- **stack:** meta-model uczy się wag zadań. Potrzebuje kompletu nagrań.
- **mstack:** najpierw średnia po zadaniach w obrębie każdej modalności, potem meta-model łączy modalności (tekst, timing, A1).

---

## 4. Porównania A vs B

### 4.1 eGeMAPS vs ComParE

| | eGeMAPS (88) | ComParE (6373) |
|---|---|---|
| Fuzja 3 zadań, najlepszy | **0.641** (MLP) | 0.617 (LR) |
| CTD | **0.630** | 0.580 |
| SFT | **0.623** | 0.570 |
| PFT | 0.589 | **0.604** |
| Dołożone do T1 ASR (SVM mean) | 0.766 (jako A1+A2) | 0.763 |
| Czas ekstrakcji / trenowania | sekundy | minuty |

**Wniosek:** eGeMAPS wygrywa prawie wszędzie, choć niewielką różnicą. Przy 320 osobach więcej cech nie znaczy więcej informacji, tylko więcej szumu. Autorzy PROCESS-2 dostali dla ComParE macro-F1 0.70 (MLP, CTD), my 0.55–0.58. Mają jednak jeden podział train/test, a my 25-krotną CV, więc ich wynik jest prawdopodobnie optymistyczny. **Zostajemy przy eGeMAPS.**

### 4.2 Tekst z ASR vs tekst ręczny

| | ASR (Whisper) | ASR z dosłownym promptem | ręczny |
|---|---|---|---|
| Cechy T1, najlepszy | 0.772 | **0.786** | 0.757 |
| Transformery, najlepszy | 0.688 | 0.686 | **0.816** |

**Wniosek:** to jedno z ciekawszych odkryć.
- Dla naszych cech ASR **nie szkodzi**, a nawet wypada minimalnie lepiej. Cechy były rozwijane na pipeline'ie ASR, a ręczne transkrypty mają inne konwencje zapisu (adnotacje, fragmenty słów).
- Dla transformerów ASR to katastrofa, której prompt nie łagodzi (szczegóły w §4.10).
- **Praktycznie:** w aplikacji, gdzie mamy wyłącznie ASR, proste cechy są lepszym wyborem niż transformer.

### 4.3 Cechy T1 vs transformery
- **Na tekście ręcznym:** transformer wygrywa o około 0.05 (0.82 vs 0.76).
- **Na ASR:** cechy wygrywają o około 0.08 (0.77 vs 0.69).
- Cechy są wytłumaczalne, tanie i działają bez GPU.
- **Wniosek:** do produkcji idą cechy. Transformer zostaje w notatkach jako górna granica tego, ile informacji jest w samym tekście. Dosłowny prompt nie poprawił transformerów (0.686 vs 0.688), a cechy tak, więc przewaga cech na ASR jeszcze rośnie (0.78 vs 0.69).

### 4.4 Warianty eGeMAPS (A1)

| Wariant | Sam (najlepszy) | W mstack z T1 ASR + timing (MLP, gender) |
|---|---|---|
| bez A1 | – | 0.763 |
| pełny (88 × 3 zadania) | 0.641 | 0.762 |
| k-best (najlepsze cechy wybrane w treningu) | 0.627 (CTD: 0.660) | 0.763 |
| PCA | 0.613 | 0.760 |
| uśredniony po zadaniach („profil głosu”) | 0.621 | **0.768** |

**Wniosek:**
- **PCA szkodzi**, zwłaszcza z MLP i na PFT (spadek do około 0.47–0.55). Główne składowe łapią zmienność związaną z płcią i nagraniem, a nie z chorobą.
- k-best pomaga tylko na CTD.
- Uśredniony profil głosu daje najlepszą fuzję, ale przewaga 0.005 to remis.
- **A1 nie wnosi mierzalnej informacji ponad tekst i timing, ale też nie szkodzi.**

### 4.5 Sam tekst vs tekst + audio

| | Sam T1 ASR | + timing | + A1+A2 | + ComParE |
|---|---|---|---|---|
| SVM, mean, standard | **0.769** | – | 0.766 | 0.763 |
| MLP, gender | 0.762 (mean) | 0.763 (mstack) | 0.768 (mstack, A1 uśr.) | – |

**Wniosek:** audio nie dokłada informacji, której nie ma już w transkrypcie. Na tym zbiorze tekst dominuje. Audio zostawiamy jednak w modelu z dwóch powodów:
1. jest niezależne od języka, więc stanowi zabezpieczenie na wypadek gorszego polskiego ASR;
2. barwa głosu będzie przydatna w normie osobistej (zmiana u tej samej osoby), czego tutaj nie da się zmierzyć.

### 4.6 Zadania: CTD vs SFT vs PFT

| | CTD (opis obrazka) | SFT (zwierzęta) | PFT (litera P) |
|---|---|---|---|
| T1 ASR | 0.700 | 0.731 | **0.735** |
| Timing | **0.699** | 0.629 | 0.611 |
| eGeMAPS | **0.630** | 0.623 | 0.589 |
| Transformer ręczny | 0.752 | **0.788** | 0.759 |
| Transformer ASR | 0.654 | **0.664** | 0.645 |

**Wniosek:**
- Fluencja (SFT, PFT) najlepiej sprawdza się na tekście.
- Opis obrazka (CTD) najlepiej sprawdza się na rytmie i barwie głosu.
- Zadania się uzupełniają: fuzja trzech zadań (0.77) jest wyraźnie lepsza od najlepszego pojedynczego zadania (0.735).
- **W aplikacji warto zachęcać do nagrania wszystkich trzech.**

### 4.7 mean vs stack vs mstack
- **mean vs stack** (T1 ASR, standard): mean jest równy albo lepszy (MLP 0.772 vs 0.765, LR 0.766 vs 0.757). Meta-model na 320 osobach nie ma z czego się nauczyć lepszych wag niż równe.
- **mstack vs mean** (T1 ASR + timing, gender): mstack wygrywa u wszystkich trzech algorytmów, choć minimalnie (+0.006). To jedyna zmiana architektury, która daje spójny, choć mały zysk.
- **Praktycznie:** mean i mstack działają przy niepełnej sesji, stack nie. Zwykłego stackingu nie bierzemy pod uwagę w produkcji.

### 4.8 Normalizacja standard vs po płci

| Model | AUC standard → gender | spec_gap standard → gender |
|---|---|---|
| T1 ASR, MLP, mean | 0.772 → 0.762 | 0.19 → 0.16 |
| T1 ASR, SVM, mean | 0.769 → 0.761 | 0.23 → 0.14 |
| T1 ASR, LR, mean | 0.766 → 0.751 | 0.30 → 0.14 |
| T1 ASR + A1+A2, SVM, mean | 0.766 → 0.755 | 0.34 → 0.10 |
| eGeMAPS k-best, SVM, mean | 0.627 → 0.626 | 0.15 → −0.08 |

**Wniosek:** za około 1 punkt AUC dostajemy wyraźnie sprawiedliwszy model. Dla aplikacji dla seniorów fałszywy alarm to realna szkoda (stres, niepotrzebna wizyta), więc ten koszt warto ponieść.

### 4.9 DistilBERT vs RoBERTa vs XLM-R

| | DistilBERT | RoBERTa | XLM-R |
|---|---|---|---|
| Tekst ręczny | 0.807 | 0.786 | **0.816** |
| Tekst ASR | 0.666 | 0.686 | **0.688** |
| Języki | angielski | angielski | ~100, w tym polski |

**Wniosek:** XLM-R jest najlepszy albo równy najlepszemu i jako jedyny obsługuje polski. Jeśli wrócimy do transformerów, to tylko do niego.

### 4.10 Zwykły ASR vs ASR z dosłownym promptem

**Na czym polega zmiana:** Whisper dostaje na start krótki tekst pełen *um*, *uh*, powtórzeń i urwanych zdań. Naśladuje jego styl i przestaje „sprzątać” mowę. Prompt nie zawiera słów z zadań (zwierząt, słów na „p”, niczego z obrazka), żeby nie podpowiadał treści. Poza promptem wszystko jest takie samo jak w zwykłym ASR.

| Transkrypcja | Zwykły ASR | Z promptem | Ręczny |
|---|---|---|---|
| WER (wszystkie zadania) | 0.194 | **0.165** | – |
| WER bez wypełniaczy | 0.142 | 0.134 | – |
| Słowa względem ręcznych | 0.89 | **0.97** | 1.00 |
| Wypełniacze na 100 słów | 0.4 | **6.0** | 6.6 |
| Powtórzenia na 100 słów, PFT: zdrowi / MCI / demencja | 1.1 / 0.7 / 1.0 | **1.3 / 2.1 / 4.4** | 1.5 / 2.1 / 3.4 |

| Model (CV AUC) | Zwykły ASR | Z promptem |
|---|---|---|
| MLP, gender, mean, sam T1 | 0.762 | **0.784** |
| MLP, gender, mstack T1 + timing + eGeMAPS uśr. | 0.768 | **0.780** |
| SVM, gender, mean, sam T1 | 0.761 | 0.772 |
| LR, gender, mean, sam T1 | 0.751 | 0.750 |
| Timing (A2), LR, mean | 0.698 | 0.700 |
| XLM-R, 3 zadania | 0.688 | 0.686 |
| AUC u mężczyzn (MLP, gender, mean) | 0.741 | **0.769** |

**Wniosek:**
- Prompt poprawia wynik w **23 z 30 par** modeli na cechach, średnio o +0.008. Najwięcej zyskuje MLP (+0.011 do +0.026), LR prawie nic. Nowa informacja działa więc raczej w połączeniu z innymi cechami niż liniowo.
- Transformery: 6 z 12 par, czyli bez efektu. Ich wyniki zmieniają się między uruchomieniami bardziej niż wynosi efekt promptu (§3.5).
- Zysk pochodzi głównie z **powtórzeń** i pełniejszej liczby słów. Same wypełniacze nie różnią się między grupami, również w transkryptach ręcznych.
- Przy okazji poprawia się wynik u mężczyzn (AUC 0.74 → 0.77), czyli w grupie, w której model był najsłabszy.
- Sprawdziliśmy tylko jeden prompt, napisany bez patrzenia na wyniki, więc nie jest on dopasowany do danych.
- **Ryzyko: wyciek promptu.** W 7 z 1200 nagrań (0.6%) w transkrypcji pojawiła się fraza z promptu, której nie ma w transkrypcie ręcznym. Jest to potencjalnie groźne, bo prompt zawiera dokładnie te sygnały, które mierzymy (*um*, *I I*). Od wersji 1.1 (`03b` §4b) filtrujemy go już w treningu, a worker użyje tego samego kodu:
  - **Tekst budujemy tylko ze słów, które aligner znalazł w nagraniu.** Segment, którego nie da się dopasować do dźwięku („backtrack failed”), wypada w całości. Usunęło to 21 słów i 2 z 7 wycieków.
  - **Usuwamy ciągi co najmniej 4 słów promptu w jego kolejności**, razem z przylegającymi wypełniaczami. Pojedyncze frazy, które ludzie naprawdę mówią („let me think”, „you know”, „there is”), zostają. W naszych danych reguła nie znalazła żadnego takiego ciągu.
  - **Fałszywe alarmy: 0.** Stosując regułę do ręcznych transkryptów, nie wycięlibyśmy ani jednego słowa prawdziwej mowy.
  - W workerze dodatkowo nagranie, w którym po filtrze zostało bardzo mało słów, nie trafia do normy osobistej.
- **Pozostałe 5 przypadków obejrzeliśmy po kolei.** To nie jest powtarzanie promptu w ciszy, tylko **podmiana krótkiego, niewyraźnego dźwięku na frazę z promptu**:
  - *yeah* → *you know*;
  - *no* → *you know*;
  - *umm* → *oh let me think*;
  - jedno *you know* wstawione w płynną mowę;
  - jeden przypadek to najpewniej prawdziwa mowa: zwykły ASR też usłyszał *you know*, a transkrybent go pominął.
  - Wszystkie mają bardzo niski align score (0.14–0.50 przy średniej 0.72–0.81 dla nagrania), ale ten prawdziwy też, więc sam score ich nie rozdzieli.
  - Skala: 4 frazy na około 86 tys. słów. **Na modele to nie wpływa**: cechy T1 wyszły identyczne jak przed filtrem.
  - Opcja dla workera: usuwać frazy z promptu z align score < 0.5. Usunięcie prawdziwego *you know* nic nie kosztuje, ale najpierw trzeba to zmierzyć na transkryptach ręcznych.
- **A2 z transkrypcji z promptem (wersja 1.1).** Tempo mowy i tempo artykulacji liczymy ze słów ASR z promptem, po filtrze i bez wypełniaczy, czyli tak samo jak w workerze. Prawie nic to nie zmienia: pauzy są identyczne, a tempo ma ρ ≈ 0.98 względem zwykłego A2, wyniki w granicach ±0.02. Zostawiamy to dla spójności treningu z produkcją. Modele z promptem używają tego A2 (`timing_verbatim`).
- **Inny prompt?** Rozważaliśmy i zostajemy przy obecnym. To, co przecieka, zależy od zawartości promptu:
  - same wypełniacze przeciekałyby niewykrywalnie;
  - powtórzenia podrabiałyby nasz najlepszy marker;
  - słowa z zadań podrabiałyby jednostki informacyjne.
  - Obecny prompt przecieka rzadko, wykrywalnie (znane frazy, niski score) i nie w powtórzenia. Zmiana oznaczałaby ponowny ASR 1200 nagrań dla pomijalnego zysku.
- **Polski:** prompt trzeba napisać od nowa z polskimi wypełniaczami (*yyy*, *eee*, *mmm*). Według tych samych zasad: wypełniacze, jedna lub dwie charakterystyczne frazy (unikać tych, które łatwo „usłyszeć” w każdym mruknięciu), bez powtórzeń i bez słów z zadań. Warto sprawdzić 2–3 warianty tak samo jak tutaj.
- **Decyzja:** w produkcji używamy ASR z obecnym dosłownym promptem i filtrem wycieku.

---

## 5. Model wybrany na teraz

**`mlp|gender|fusion_mstack|text_verbatim+timing_verbatim+egemaps_avg`**. Wynik automatycznego wyboru w 05 (ASR z promptem w wersji 1.1).

| Metryka (CV) | Wartość | Poprzednio (bez promptu) |
|---|---|---|
| ROC-AUC | 0.780 ± 0.059 | 0.768 ± 0.053 |
| macro-F1 | 0.705 | 0.690 |
| sensitivity / specificity | 0.68 / 0.73 | 0.64 / 0.74 |
| sens@spec85 | 0.56 | 0.53 |
| AUC kobiety / mężczyźni | 0.83 / 0.77 | 0.82 / 0.74 |
| specificity kobiety / mężczyźni | 0.87 / 0.68 | 0.81 / 0.68 |

**Dlaczego ten model**
- Spełnia warunki produkcyjne:
  - tekst z ASR (z dosłownym promptem), a nie ręczny;
  - fuzja działająca przy niepełnej sesji;
  - normalizacja po płci.
- Najwyższe AUC wśród kandydatów ma sam tekst z promptem (MLP, mean: 0.784). Wariant z A1 (0.780) mieści się w 1 SE od niego (SE ≈ 0.012), więc to remis.
- Spośród remisujących wybieramy wariant z A1 (reguła `PREFER_A1`), bo cechy głosu nie zależą od języka i przydadzą się w normie osobistej.
- **To decyzja projektowa, a nie wynik CV.**
- **Uwaga:** wariant z A1 ma większą lukę płci (spec_gap 0.20) niż sam tekst (0.15) albo tekst + timing bez A1 (0.14). Składają się na to wyższa specificity u kobiet (0.87 wobec 0.85–0.86) i nieco niższa u mężczyzn (0.68 wobec 0.70–0.72). Różnice są małe i w granicach szumu, ale idą w złą stronę. Sprawdzimy to na TEST. Jeśli się potwierdzą, rozważymy `FINAL_OVERRIDE` na wariant bez A1.

**Co to znaczy w praktyce:** jeśli ustawimy próg tak, żeby fałszywie alarmować u co siódmego zdrowego seniora, złapiemy mniej więcej połowę osób z zaburzeniami poznawczymi. Jako pojedynczy pomiar to za mało na diagnozę, ale tego nie zakładaliśmy. Model ma dawać sygnał, którego **zmianę w czasie** śledzi norma osobista.

**Wynik na zbiorze TEST:** _do uzupełnienia po uruchomieniu `EVALUATE_TEST = True` (jednorazowo)._

---

## 6. Ograniczenia i co dalej

- **Mały zbiór.** 320 osób w treningu sprawia, że różnice poniżej 0.02 AUC są nierozstrzygalne. Większości porównań „który lepszy” nie da się wygrać, można je co najwyżej zremisować.
- **Model działa gorzej u mężczyzn** (AUC 0.70–0.77 wobec 0.82–0.85 u kobiet; dosłowny prompt trochę tę różnicę zmniejsza). Normalizacja po płci wyrównuje próg, ale nie zdolność rozróżniania. Warto to uwzględnić w opisie ograniczeń i w komunikacji wyników.
- **„Górna granica” z ręcznymi transkryptami** w przypadku cech T1 nie jest górną granicą (0.73–0.75 < 0.78). Prawdziwą granicą dla samego tekstu jest transformer na tekście ręcznym (0.82).
- **Język.** Wszystko przetestowano na angielskim. Przy polskim najbardziej ucierpią cechy T1 (listy słów, WordNet) i dosłowny prompt (polskie wypełniacze). A1 i A2 powinny przenieść się prawie bez zmian.
- **Następne kroki:**
  1. jednorazowa ocena na TEST (`EVALUATE_TEST = True` w 05);
  2. eksport wybranego modelu dla workera, razem z promptem Whispera i filtrem wycieku promptu (tekst tylko ze słów dopasowanych do nagrania + reguła n-gramów promptu).
