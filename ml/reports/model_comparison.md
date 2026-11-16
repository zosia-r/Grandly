# Porównanie przetestowanych metod – moduł analizy głosu

> - `ml/results/05_cv_results.csv`: walidacja krzyżowa na TRAIN (320 osób), 311 konfiguracji;
> - `ml/results/05_models_info.json`: model końcowy i **jednorazowa ocena na TEST (80 osób)**.

## Model końcowy
- MLP z normalizacją po płci, fuzja *mstack* tekstu z ASR z dosłownym promptem, cech czasowych (też z promptem) i eGeMAPS uśrednionego po zadaniach.
  - CV: AUC **0.780 ± 0.059** (bez promptu było 0.768).
  - **TEST: AUC 0.807 [95% CI 0.703–0.897].** Model uogólnia się na nowe osoby. Jest wyraźnie lepszy od modelu bazowego.

```mermaid
flowchart TB
    subgraph S["Sesja: 3 nagrania (~60 s każde)"]
        direction LR
        SFT["SFT<br/>wymień zwierzęta"]
        PFT["PFT<br/>słowa na literę P"]
        CTD["CTD<br/>opis obrazka"]
    end

    S --> VAD & ASR & SMILE

    subgraph P["Przetwarzanie (każde nagranie osobno)"]
        VAD["Silero VAD<br/>segmenty mowy i ciszy"]
        ASR["WhisperX large-v3<br/>+ dosłowny prompt<br/>(zachowuje um, powtórzenia)"]
        ALIGN["alignment słów<br/>(znaczniki czasu)"]
        SMILE["openSMILE eGeMAPSv02<br/>88 cech głosu"]
        ASR --> ALIGN
    end

    subgraph F["Cechy"]
        T1["T1 – tekst, per zadanie<br/>wszystkie: liczba słów, wypełniacze<br/>SFT/PFT: poprawne słowa, powtórzenia,<br/>klastry semantyczne, przebieg w czasie<br/>CTD: jednostki informacyjne,<br/>zaimki, informatywność"]
        A2["A2 – timing, per zadanie (10)<br/>pauzy, odsetek ciszy,<br/>tempo mowy i artykulacji"]
        A1["A1 – eGeMAPS uśredniony<br/>z 3 nagrań: profil głosu (88)"]
    end

    ALIGN --> T1
    ALIGN -- "liczba słów bez wypełniaczy" --> A2
    VAD --> A2
    SMILE --> A1

    NORM["Skalowanie po płci"]
    T1 & A2 & A1 --> NORM

    subgraph M["Modele (scikit-learn)"]
        direction LR
        subgraph MT["modalność: tekst"]
            MT1["MLP SFT"] & MT2["MLP PFT"] & MT3["MLP CTD"] --> AVT["średnia"]
        end
        subgraph MA["modalność: timing"]
            MA1["MLP SFT"] & MA2["MLP PFT"] & MA3["MLP CTD"] --> AVA["średnia"]
        end
        subgraph MV["modalność: głos"]
            MV1["MLP"]
        end
    end

    NORM --> MT & MA & MV

    META["meta-model: regresja logistyczna<br/>3 wagi, po jednej na modalność<br/>"]
    AVT -- "p tekst" --> META
    AVA -- "p timing" --> META
    MV1 -- "p głos" --> META

    META --> OUT["P(MCI lub demencja)<br/>TEST AUC 0.807"]
    OUT -.-> APP["aplikacja: norma osobista<br/>zmiana wyniku w czasie,<br/>nie sztywny próg"]
```

- **MLP:** jedna warstwa ukryta (50 neuronów), siła regularizacji `alpha` dobierana zagnieżdżoną walidacją krzyżową, osobno dla każdego z 7 modeli.
- **Niepełna sesja:** wewnątrz modalności jest zwykła średnia, więc brak jednego zadania zmniejsza tylko liczbę uśrednianych wyników.
- **Czego tu nie ma:** transformerów (DistilBERT, RoBERTa, XLM-R) ani ComParE. Służyły tylko do porównań.
- Prawdopodobieństwo na wyjściu nie jest skalibrowane, dlatego aplikacja ma śledzić jego zmianę, a nie porównywać je ze stałym progiem.

---

## 1. Metryki

- **ROC-AUC** to główna metryka.
  - 0.5 oznacza zgadywanie, 1.0 idealne rozdzielenie.
  - Mierzy, jak dobrze model **porządkuje** osoby od najmniej do najbardziej zagrożonych, niezależnie od progu decyzji.
  - Chcemy, aby osoba chora dostała wyższy wynik niż zdrowa
  - W aplikacji patrzymy na zmiany wyniku w czasie, więc właśnie ta zdolność jest dla nas najważniejsza.
- **sens@spec85** odpowiada na pytanie: jaki odsetek chorych złapiemy, jeśli dopuścimy fałszywy alarm u 15% zdrowych?
- **spec_gap** to różnica specificity między kobietami a mężczyznami.
  - Wartość dodatnia oznacza, że model częściej fałszywie alarmuje u zdrowych mężczyzn.
  - Chcemy, żeby była bliska zeru.
- **Walidacja:** 5 foldów × 5 seedów daje 25 ocen na model. Hiperparametry stroiliśmy wewnątrz każdego foldu, więc nie ma przecieku.
- **Szum:** odchylenie standardowe AUC między foldami wynosi około 0.05, a błąd standardowy średniej około 0.01.
  - **Różnice poniżej 0.01–0.02 AUC traktujemy jako remis.**
- **Punkty odniesienia:**
  - klasyfikator zawsze wskazujący „zdrowy”: AUC 0.50;
  - model na samym wieku i płci: AUC **0.496**.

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
- Wyraźnie lepiej działają u kobiet niż u mężczyzn: AUC 0.82–0.85 wobec 0.68–0.77.

### 3.2 eGeMAPS (A1) – 88 cech głosu
Wysokość, głośność, jitter, shimmer, formanty. openSMILE, ten sam zestaw co u autorów PROCESS-2.

**Zalety**
- **Niezależny od języka i od ASR.** Działa tak samo po polsku i nie psuje się przez błędy transkrypcji.
- Standard w literaturze, dobrze opisany, dość mały (88 cech).
- Nadaje się do normy osobistej: barwa głosu konkretnej osoby jest stabilna, więc jej zmiana może coś znaczyć.

**Wady**
- Słaby sam w sobie: 0.59–0.66 na pojedynczych zadaniach, 0.64 w fuzji 3 zadań.
- **Mocno koduje płeć.** Bez normalizacji spec_gap dochodzi do 0.34. Z normalizacją po płci luka prawie znika, ale AUC nie rośnie.
- Wrażliwy na mikrofon i otoczenie. W danych PROCESS-2 tego nie widać, w aplikacji będzie widać.
- Żaden z próbowanych zabiegów (k-best, PCA, uśrednienie po zadaniach) nie wycisnął z niego więcej niż +0.01–0.02 (szczegóły w §4.3).

### 3.3 Timing (A2) – 10 cech czasowych
Pauzy, odsetek ciszy, tempo mowy. Pauzy i cisza pochodzą z segmentów VAD (Silero), tempo mowy z liczby słów w transkrypcji ASR.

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
- Same z siebie mają małą lukę płci (spec_gap od −0.01 do 0.09 na tekście ręcznym) bez żadnej normalizacji.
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
- Nie poprawia samego rozróżniania u mężczyzn (AUC_M nadal 0.68–0.77). Wyrównuje tylko próg.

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
| CTD | **0.633** | 0.580 |
| SFT | **0.623** | 0.570 |
| PFT | 0.589 | **0.604** |
| Dołożone do T1 ASR (SVM mean) | 0.766 (jako A1+A2) | 0.763 |
| Czas ekstrakcji / trenowania | sekundy | minuty |

**Wniosek:** eGeMAPS wygrywa prawie wszędzie, choć niewielką różnicą. Przy 320 osobach więcej cech nie znaczy więcej informacji, tylko więcej szumu. Autorzy PROCESS-2 dostali dla ComParE macro-F1 0.70 (MLP, CTD), my 0.55–0.58. Mają jednak jeden podział train/test, a my 25-krotną CV, więc ich wynik jest prawdopodobnie optymistyczny. **Zostajemy przy eGeMAPS.**

### 4.2 Cechy T1 vs transformery
- **Na tekście ręcznym:** transformer wygrywa o około 0.05 (0.82 vs 0.76).
- **Na ASR:** cechy wygrywają o około 0.08 (0.77 vs 0.69).
- Cechy są wytłumaczalne, tanie i działają bez GPU.
- **Wniosek:** do produkcji idą cechy. Transformer zostaje w notatkach jako górna granica tego, ile informacji jest w samym tekście. Dosłowny prompt nie poprawił transformerów (0.686 vs 0.688), a cechy tak, więc przewaga cech na ASR jeszcze rośnie (0.78 vs 0.69).

### 4.3 Warianty eGeMAPS (A1)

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

### 4.4 Sam tekst vs tekst + audio

| | Sam T1 ASR | + timing | + A1+A2 | + ComParE |
|---|---|---|---|---|
| SVM, mean, standard | **0.769** | – | 0.766 | 0.763 |
| MLP, gender | 0.762 (mean) | 0.763 (mstack) | 0.768 (mstack, A1 uśr.) | – |

**Wniosek:** audio nie dokłada informacji, której nie ma już w transkrypcie. Na tym zbiorze tekst dominuje. Audio zostawiamy jednak w modelu z dwóch powodów:
1. jest niezależne od języka, więc stanowi zabezpieczenie na wypadek gorszego polskiego ASR;
2. barwa głosu będzie przydatna w normie osobistej (zmiana u tej samej osoby), czego tutaj nie da się zmierzyć.

### 4.5 Zadania: CTD vs SFT vs PFT

| | CTD (opis obrazka) | SFT (zwierzęta) | PFT (litera P) |
|---|---|---|---|
| T1 ASR | 0.700 | 0.731 | **0.735** |
| Timing | **0.699** | 0.629 | 0.611 |
| eGeMAPS | **0.633** | 0.623 | 0.589 |
| Transformer ręczny | 0.752 | **0.788** | 0.759 |
| Transformer ASR | 0.654 | **0.664** | 0.645 |

**Wniosek:**
- Fluencja (SFT, PFT) najlepiej sprawdza się na tekście.
- Opis obrazka (CTD) najlepiej sprawdza się na rytmie i barwie głosu.
- Zadania się uzupełniają: fuzja trzech zadań (0.77) jest wyraźnie lepsza od najlepszego pojedynczego zadania (0.735).
- **W aplikacji warto zachęcać do nagrania wszystkich trzech.**

### 4.6 mean vs stack vs mstack
- **mean vs stack** (T1 ASR, standard): mean jest równy albo lepszy (MLP 0.772 vs 0.765, LR 0.766 vs 0.757). Meta-model na 320 osobach nie ma z czego się nauczyć lepszych wag niż równe.
- **mstack vs mean** (T1 ASR + timing, gender): mstack wygrywa u wszystkich trzech algorytmów, choć minimalnie (+0.006). To jedyna zmiana architektury, która daje spójny, choć mały zysk.
- **Praktycznie:** mean i mstack działają przy niepełnej sesji, stack nie. Zwykłego stackingu nie bierzemy pod uwagę w produkcji.

### 4.7 Normalizacja standard vs po płci

| Model | AUC standard → gender | spec_gap standard → gender |
|---|---|---|
| T1 ASR, MLP, mean | 0.772 → 0.762 | 0.19 → 0.16 |
| T1 ASR, SVM, mean | 0.769 → 0.761 | 0.23 → 0.14 |
| T1 ASR, LR, mean | 0.766 → 0.751 | 0.30 → 0.14 |
| T1 ASR + A1+A2, SVM, mean | 0.766 → 0.755 | 0.34 → 0.10 |
| eGeMAPS k-best, SVM, mean | 0.627 → 0.626 | 0.15 → −0.08 |

**Wniosek:** za około 1 punkt AUC dostajemy wyraźnie sprawiedliwszy model. Dla aplikacji dla seniorów fałszywy alarm to realna szkoda (stres, niepotrzebna wizyta), więc ten koszt warto ponieść.

### 4.8 DistilBERT vs RoBERTa vs XLM-R

| | DistilBERT | RoBERTa | XLM-R |
|---|---|---|---|
| Tekst ręczny | 0.807 | 0.786 | **0.816** |
| Tekst ASR | 0.666 | 0.686 | **0.688** |
| Języki | angielski | angielski | ~100, w tym polski |

**Wniosek:** XLM-R jest najlepszy albo równy najlepszemu i jako jedyny obsługuje polski. Jeśli wrócimy do transformerów, to tylko do niego.

### 4.9 Zwykły ASR vs ASR z dosłownym promptem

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
  - Plan dla workera: nagranie, w którym po filtrze zostało bardzo mało słów, nie trafia do normy osobistej.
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

## 5. Model końcowy

**`mlp|gender|fusion_mstack|text_verbatim+timing_verbatim+egemaps_avg`**. Wynik automatycznego wyboru w 05 (ASR z promptem w wersji 1.1), ustalony przed oceną na TEST.

### 5.1 Wynik w CV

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
- **Uwaga:** wariant z A1 ma większą lukę płci (spec_gap 0.20) niż sam tekst (0.15) albo tekst + timing bez A1 (0.14). Składają się na to wyższa specificity u kobiet (0.87 wobec 0.85–0.86) i nieco niższa u mężczyzn (0.68 wobec 0.70–0.72). Różnice są małe i w granicach szumu, ale idą w złą stronę. Mimo to przed oceną na TEST zostaliśmy przy regule `PREFER_A1`, bo wybór modelu musi być ustalony, zanim zobaczymy TEST. Lukę płci na TEST raportujemy, ale nie zmieniamy już na jej podstawie modelu.

**Co to znaczy w praktyce (według CV):** jeśli ustawimy próg tak, żeby fałszywie alarmować u co siódmego zdrowego seniora, złapiemy mniej więcej połowę osób z zaburzeniami poznawczymi. Jako pojedynczy pomiar to za mało na diagnozę, ale tego nie zakładaliśmy. Model ma dawać sygnał, którego **zmianę w czasie** śledzi norma osobista.

### 5.2 Wynik na TEST (jednorazowo)

TEST to 80 osób (40 zdrowych, 30 MCI, 10 z demencją), których model ani razu nie widział. Każdy porównywany model został dopasowany na całym TRAIN i raz oceniony na TEST. W nawiasach podajemy 95% przedział ufności z bootstrapu (2000 losowań).

| Model | AUC w CV | **AUC na TEST** | macro-F1 (TEST, próg 0.5) |
|---|---|---|---|
| **Model końcowy** (T1 z promptem + timing + eGeMAPS uśr., MLP, gender, mstack) | 0.780 | **0.807** [0.703, 0.897] | 0.711 |
| Ten sam model na ręcznych transkryptach („upper bound”) | 0.732 | 0.850 [0.752, 0.934] | 0.762 |
| ComParE (najlepszy w CV: LR, mean) | 0.617 | 0.651 [0.523, 0.768] | 0.575 |
| Wiek + płeć | 0.496 | 0.463 [0.332, 0.596] | 0.537 |
| Klasyfikator „zawsze zdrowy” | 0.500 | 0.500 | 0.333 |
| DistilBERT, tekst z ASR | 0.666 | 0.728 [0.608, 0.837] | 0.515 |
| RoBERTa, tekst z ASR | 0.686 | 0.791 [0.677, 0.891] | 0.721 |
| XLM-R, tekst z ASR | 0.688 | 0.809 [0.702, 0.898] | 0.707 |
| DistilBERT, tekst ręczny | 0.807 | 0.939 [0.887, 0.979] | 0.850 |

**Różnice AUC na TEST (model końcowy minus inny model), z bootstrapu na tych samych losowaniach:**

| Porównanie | ΔAUC | 95% CI | Istotna? |
|---|---|---|---|
| końcowy − wiek + płeć | +0.344 | [0.183, 0.503] | **tak** |
| końcowy − „zawsze zdrowy” | +0.307 | [0.203, 0.397] | **tak** |
| końcowy − ComParE | +0.156 | [0.043, 0.276] | **tak** |
| końcowy − ten sam model na ręcznych transkryptach | −0.043 | [−0.109, 0.018] | nie |

Różnic względem transformerów nie ma: ich tabela przepadła razem z outputami notebooka, a dotrenowania na GPU nie da się odtworzyć co do liczby. Z szerokości przedziałów wynika jednak, że różnice rzędu 0.02–0.08 nie byłyby istotne.

**Macierz pomyłek modelu końcowego (TEST):**

| Próg | Zdrowi: OK / fałszywy alarm | Chorzy: przeoczeni / wykryci | sensitivity | specificity |
|---|---|---|---|---|
| 0.5 | 26 / 14 | 9 / 31 | 0.78 | 0.65 |
| 0.529 (ustawiony na TRAIN pod specificity 0.85) | 27 / 13 | 10 / 30 | 0.75 | **0.68** |

**Według płci (TEST, próg 0.5):**

| | n | AUC | sensitivity | specificity |
|---|---|---|---|---|
| kobiety | 39 | 0.81 | 0.78 | 0.67 |
| mężczyźni | 41 | 0.80 | 0.77 | 0.63 |

**Co z tego wynika:**
- **Model się uogólnia.** AUC na TEST (0.807) jest zgodne z CV (0.780), a przedział ufności mieści wynik z CV. Model jest wyraźnie i istotnie lepszy od danych demograficznych i od ComParE.
- **TEST okazał się „łatwiejszy” niż przeciętny fold CV.** Prawie każdy model wypada na nim lepiej niż w CV: ręczne transkrypty +0.12, transformery +0.06 do +0.13. Wartości bezwzględne z TEST są więc optymistyczne. Wiarygodniejszą miarą jest CV z 25 ocenami, a TEST potwierdza, że nie przeuczyliśmy się na TRAIN.
- **Transformery na ASR wypadły na TEST tak samo jak nasz model** (XLM-R 0.809, RoBERTa 0.791), choć w CV były o około 0.09 gorsze. Możliwe przyczyny:
  - przy ocenie na TEST uczą się na około 256 osobach (TRAIN minus 20% na early stopping), a w CV na około 205 (fold minus te same 20%). Przy tak małych danych to może być odczuwalne, więc w CV mogą być niedoszacowane;
  - jedno dotrenowanie na 80 osobach to duży szum (wahania rzędu ±0.04 widzieliśmy nawet na identycznym tekście, §3.5).
  - Modelu na tej podstawie nie zmieniamy, bo wybór musiał być ustalony przed TEST. Przy polskiej wersji warto jednak sprawdzić XLM-R w CV z kilkoma powtórzeniami.
- **Ręczne transkrypty na TEST są lepsze od ASR** (0.850 vs 0.807), odwrotnie niż w CV (0.732 vs 0.780). Różnica jest nieistotna, więc obie obserwacje mieszczą się w szumie. Wniosek z CV, że ASR „nie szkodzi” cechom T1, trzeba więc traktować ostrożnie.
- **Luka płci z CV na TEST się nie pojawiła.** AUC u kobiet i mężczyzn jest praktycznie równe, a specificity różni się o 0.04 (w CV o 0.20). Przy 39 i 41 osobach to słaby dowód, ale obawa z §5.1 się nie potwierdziła.
- **Próg z TRAIN się nie przeniósł.** Próg dobrany na predykcjach out-of-fold z TRAIN tak, żeby fałszywie alarmować u 15% zdrowych, na TEST fałszywie alarmował u 33%. Przyczyny:
  - predykcje OOF pochodzą z modeli uczonych na 80% danych, a model końcowy na 100%, więc skala prawdopodobieństw się przesuwa;
  - MLP nie jest skalibrowany.
  - Dla aplikacji wynika z tego, że **surowe prawdopodobieństwo modelu nie nadaje się na sztywny próg alarmu.** To dodatkowy argument za normą osobistą (zmiana względem własnych pomiarów seniora). Gdyby potrzebny był próg bezwzględny, trzeba go skalibrować osobno, np. kalibracją na predykcjach out-of-fold modelu dopasowanego tak jak końcowy.
- **Na progu 0.5:** model wykrywa 31 z 40 osób z zaburzeniami, ale fałszywie alarmuje u 14 z 40 zdrowych. Jako jednorazowy test przesiewowy to za dużo fałszywych alarmów. Model ma jednak służyć do śledzenia zmian w czasie, a nie do jednorazowej diagnozy.
- **Dla porównania z PROCESS-2:** autorzy podają macro-F1 na tym samym podziale TEST. Nasz model ma 0.71, ich najlepszy ComParE 0.70 (MLP, sam CTD), a ich transformery 0.80–0.85. Te ostatnie są jednak optymistyczne, bo early stopping i learning rate dobierali na TEST. Nasz ComParE ma na TEST 0.58.

---

<!-- APPENDIX-A-START (generated from results/05_cv_results.csv – regenerate, do not edit by hand) -->
## Dodatek A. Wszystkie przetestowane modele (CV na TRAIN)

Wszystkie 311 konfiguracji z `ml/results/05_cv_results.csv`. Każda była oceniona tak samo: 5 foldów × 5 seedów (transformery: 5 foldów × 1 seed), z zagnieżdżonym strojeniem hiperparametrów. Wartości z CV, nie z TEST.

- **★** model końcowy; **T** oceniony też na TEST (§5.2).
- **Fuzja:** *mean* to średnia prawdopodobieństw z 3 zadań, *stack* to meta-model LR na 3 zadaniach, *mstack* to średnia po zadaniach w każdej modalności, a potem meta-model LR na modalnościach (§3.8).
- **Skalowanie:** *standard* to jeden skaler dla wszystkich, *płeć* to osobny skaler dla kobiet i mężczyzn (§3.6).
- **AUC K / M:** AUC osobno u kobiet i mężczyzn. **spec_gap:** specificity kobiet minus mężczyzn przy progu 0.5 (dodatnia oznacza więcej fałszywych alarmów u mężczyzn).
- Różnice poniżej ~0.02 AUC to szum (§1). Transformery: poniżej ~0.03–0.04 (§3.5).

### A.1 Najlepsze 20 konfiguracji

| # | Cechy / model | Zadanie | Fuzja | Skalowanie | Algorytm | AUC ± SD |
|---|---|---|---|---|---|---|
| 1 | XLM-R (manual) | 3 zadania | mean | – | fine-tuning | 0.816 ± 0.053 |
| 2 | DistilBERT (manual) | 3 zadania | mean | – | fine-tuning | 0.807 ± 0.054 |
| 3 | DistilBERT (manual) | SFT | – | – | fine-tuning | 0.788 ± 0.055 |
| 4 | T1 (ASR, verbatim prompt) | 3 zadania | mean | standard | MLP | 0.786 ± 0.046 |
| 5 | RoBERTa (manual) | 3 zadania | mean | – | fine-tuning | 0.786 ± 0.063 |
| 6 | T1 (ASR, verbatim prompt) | 3 zadania | mean | płeć | MLP | 0.784 ± 0.058 |
| 7 | T1 (ASR, verbatim prompt) | 3 zadania | stack | płeć | MLP | 0.782 ± 0.060 |
| 8 | T1 (ASR, verbatim prompt) | 3 zadania | stack | standard | MLP | 0.780 ± 0.049 |
| 9 | T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) + eGeMAPS (A1, mean of 3 tasks) ★ | 3 zadania | mstack | płeć | MLP | 0.780 ± 0.059 |
| 10 | T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) | 3 zadania | mstack | płeć | MLP | 0.777 ± 0.057 |
| 11 | T1 (ASR, verbatim prompt) | 3 zadania | mean | standard | SVM | 0.774 ± 0.044 |
| 12 | XLM-R (manual) | SFT | – | – | fine-tuning | 0.773 ± 0.094 |
| 13 | T1 (ASR, verbatim prompt) | 3 zadania | mean | płeć | SVM | 0.772 ± 0.052 |
| 14 | T1 (ASR) | 3 zadania | mean | standard | MLP | 0.772 ± 0.057 |
| 15 | T1 (ASR) | 3 zadania | mean | standard | SVM | 0.769 ± 0.051 |
| 16 | T1 (ASR, verbatim prompt) | 3 zadania | mean | standard | LR | 0.768 ± 0.043 |
| 17 | T1 (ASR) + timing (A2) + eGeMAPS (A1, mean of 3 tasks) | 3 zadania | mstack | płeć | MLP | 0.768 ± 0.053 |
| 18 | T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) | 3 zadania | mstack | płeć | SVM | 0.768 ± 0.054 |
| 19 | T1 (ASR, verbatim prompt) | 3 zadania | stack | standard | SVM | 0.767 ± 0.045 |
| 20 | T1 (ASR) + A1+A2 | 3 zadania | stack | standard | SVM | 0.766 ± 0.043 |

Wiele z nich to modele na ręcznych transkryptach albo zwykłe stackingi, których nie mogliśmy wybrać do produkcji (warunki w §5).

### A.2 Punkty odniesienia (2)

| Cechy / model | Zadanie | Fuzja | Skalowanie | Algorytm | AUC ± SD | sens@spec85 | AUC K / M | spec_gap | Nazwa w kodzie |
|---|---|---|---|---|---|---|---|---|---|
| age + gender T | – | – | standard | LR | 0.496 ± 0.079 | 0.14 | 0.32 / 0.35 | 1.00 | `baseline_age_gender` |
| majority T | – | – | – | – | 0.500 ± 0.000 | 0.00 | 0.50 / 0.50 | 0.00 | `baseline_majority` |

### A.3 Pojedyncze zadania (156)

Jeden model na jednym zadaniu (SFT – zwierzęta, PFT – słowa na *p*, CTD – opis obrazka). Same w sobie nie są kandydatami do produkcji, to cegiełki fuzji.

| Cechy / model | Zadanie | Fuzja | Skalowanie | Algorytm | AUC ± SD | sens@spec85 | AUC K / M | spec_gap | Nazwa w kodzie |
|---|---|---|---|---|---|---|---|---|---|
| A1+A2 | SFT | – | standard | MLP | 0.624 ± 0.065 | 0.26 | 0.66 / 0.64 | 0.24 | `mlp\|standard\|SFT\|audio` |
| A1+A2 | SFT | – | płeć | LR | 0.596 ± 0.064 | 0.26 | 0.66 / 0.56 | 0.21 | `lr\|gender\|SFT\|audio` |
| A1+A2 | SFT | – | standard | LR | 0.592 ± 0.073 | 0.25 | 0.65 / 0.59 | 0.20 | `lr\|standard\|SFT\|audio` |
| A1+A2 | SFT | – | standard | SVM | 0.563 ± 0.059 | 0.22 | 0.58 / 0.56 | 0.16 | `svm\|standard\|SFT\|audio` |
| A1+A2 | PFT | – | standard | LR | 0.608 ± 0.064 | 0.26 | 0.62 / 0.63 | 0.19 | `lr\|standard\|PFT\|audio` |
| A1+A2 | PFT | – | płeć | LR | 0.596 ± 0.070 | 0.24 | 0.61 / 0.61 | 0.00 | `lr\|gender\|PFT\|audio` |
| A1+A2 | PFT | – | standard | SVM | 0.592 ± 0.064 | 0.23 | 0.62 / 0.57 | 0.17 | `svm\|standard\|PFT\|audio` |
| A1+A2 | PFT | – | standard | MLP | 0.569 ± 0.067 | 0.19 | 0.56 / 0.59 | 0.13 | `mlp\|standard\|PFT\|audio` |
| A1+A2 | CTD | – | płeć | LR | 0.644 ± 0.049 | 0.30 | 0.66 / 0.69 | 0.02 | `lr\|gender\|CTD\|audio` |
| A1+A2 | CTD | – | standard | LR | 0.641 ± 0.053 | 0.27 | 0.65 / 0.66 | 0.15 | `lr\|standard\|CTD\|audio` |
| A1+A2 | CTD | – | standard | SVM | 0.634 ± 0.057 | 0.27 | 0.67 / 0.60 | 0.28 | `svm\|standard\|CTD\|audio` |
| A1+A2 | CTD | – | standard | MLP | 0.619 ± 0.073 | 0.27 | 0.67 / 0.58 | 0.32 | `mlp\|standard\|CTD\|audio` |
| ComParE | SFT | – | standard | SVM | 0.570 ± 0.063 | 0.23 | 0.59 / 0.54 | 0.08 | `svm\|standard\|SFT\|compare` |
| ComParE | SFT | – | standard | MLP | 0.555 ± 0.056 | 0.24 | 0.57 / 0.52 | 0.27 | `mlp\|standard\|SFT\|compare` |
| ComParE | SFT | – | standard | LR | 0.552 ± 0.053 | 0.26 | 0.57 / 0.53 | 0.20 | `lr\|standard\|SFT\|compare` |
| ComParE | PFT | – | standard | MLP | 0.604 ± 0.065 | 0.25 | 0.60 / 0.65 | 0.13 | `mlp\|standard\|PFT\|compare` |
| ComParE | PFT | – | standard | LR | 0.593 ± 0.074 | 0.26 | 0.59 / 0.65 | 0.11 | `lr\|standard\|PFT\|compare` |
| ComParE | PFT | – | standard | SVM | 0.535 ± 0.063 | 0.19 | 0.54 / 0.57 | 0.11 | `svm\|standard\|PFT\|compare` |
| ComParE | CTD | – | standard | LR | 0.580 ± 0.052 | 0.26 | 0.61 / 0.55 | 0.32 | `lr\|standard\|CTD\|compare` |
| ComParE | CTD | – | standard | SVM | 0.565 ± 0.074 | 0.21 | 0.62 / 0.54 | 0.25 | `svm\|standard\|CTD\|compare` |
| ComParE | CTD | – | standard | MLP | 0.558 ± 0.048 | 0.23 | 0.61 / 0.51 | 0.25 | `mlp\|standard\|CTD\|compare` |
| DistilBERT (ASR) | SFT | – | – | fine-tuning | 0.659 ± 0.041 | 0.28 | 0.66 / 0.60 | 0.09 | `tf\|DistilBERT\|asr\|SFT` |
| DistilBERT (ASR) | PFT | – | – | fine-tuning | 0.629 ± 0.073 | 0.25 | 0.65 / 0.56 | 0.07 | `tf\|DistilBERT\|asr\|PFT` |
| DistilBERT (ASR) | CTD | – | – | fine-tuning | 0.608 ± 0.045 | 0.24 | 0.61 / 0.55 | 0.03 | `tf\|DistilBERT\|asr\|CTD` |
| DistilBERT (ASR, verbatim prompt) | SFT | – | – | fine-tuning | 0.656 ± 0.065 | 0.26 | 0.65 / 0.59 | 0.06 | `tf\|DistilBERT\|verbatim\|SFT` |
| DistilBERT (ASR, verbatim prompt) | PFT | – | – | fine-tuning | 0.674 ± 0.046 | 0.33 | 0.66 / 0.61 | 0.01 | `tf\|DistilBERT\|verbatim\|PFT` |
| DistilBERT (ASR, verbatim prompt) | CTD | – | – | fine-tuning | 0.614 ± 0.054 | 0.22 | 0.60 / 0.52 | 0.09 | `tf\|DistilBERT\|verbatim\|CTD` |
| DistilBERT (manual) | SFT | – | – | fine-tuning | 0.788 ± 0.055 | 0.45 | 0.80 / 0.71 | 0.04 | `tf\|DistilBERT\|manual\|SFT` |
| DistilBERT (manual) | PFT | – | – | fine-tuning | 0.759 ± 0.081 | 0.37 | 0.75 / 0.70 | 0.06 | `tf\|DistilBERT\|manual\|PFT` |
| DistilBERT (manual) | CTD | – | – | fine-tuning | 0.752 ± 0.076 | 0.34 | 0.73 / 0.65 | 0.01 | `tf\|DistilBERT\|manual\|CTD` |
| RoBERTa (ASR) | SFT | – | – | fine-tuning | 0.659 ± 0.047 | 0.38 | 0.67 / 0.60 | 0.11 | `tf\|RoBERTa\|asr\|SFT` |
| RoBERTa (ASR) | PFT | – | – | fine-tuning | 0.628 ± 0.087 | 0.28 | 0.66 / 0.54 | 0.06 | `tf\|RoBERTa\|asr\|PFT` |
| RoBERTa (ASR) | CTD | – | – | fine-tuning | 0.653 ± 0.037 | 0.27 | 0.65 / 0.56 | 0.03 | `tf\|RoBERTa\|asr\|CTD` |
| RoBERTa (ASR, verbatim prompt) | SFT | – | – | fine-tuning | 0.653 ± 0.065 | 0.33 | 0.66 / 0.60 | 0.20 | `tf\|RoBERTa\|verbatim\|SFT` |
| RoBERTa (ASR, verbatim prompt) | PFT | – | – | fine-tuning | 0.654 ± 0.092 | 0.28 | 0.64 / 0.62 | 0.03 | `tf\|RoBERTa\|verbatim\|PFT` |
| RoBERTa (ASR, verbatim prompt) | CTD | – | – | fine-tuning | 0.646 ± 0.032 | 0.30 | 0.66 / 0.54 | 0.01 | `tf\|RoBERTa\|verbatim\|CTD` |
| RoBERTa (manual) | SFT | – | – | fine-tuning | 0.759 ± 0.084 | 0.41 | 0.75 / 0.63 | 0.09 | `tf\|RoBERTa\|manual\|SFT` |
| RoBERTa (manual) | PFT | – | – | fine-tuning | 0.738 ± 0.070 | 0.41 | 0.76 / 0.66 | 0.01 | `tf\|RoBERTa\|manual\|PFT` |
| RoBERTa (manual) | CTD | – | – | fine-tuning | 0.721 ± 0.048 | 0.39 | 0.67 / 0.73 | -0.07 | `tf\|RoBERTa\|manual\|CTD` |
| T1 (ASR) | SFT | – | standard | LR | 0.731 ± 0.054 | 0.45 | 0.81 / 0.65 | 0.26 | `lr\|standard\|SFT\|text_asr` |
| T1 (ASR) | SFT | – | płeć | LR | 0.724 ± 0.058 | 0.44 | 0.79 / 0.66 | 0.21 | `lr\|gender\|SFT\|text_asr` |
| T1 (ASR) | SFT | – | standard | SVM | 0.722 ± 0.059 | 0.46 | 0.79 / 0.67 | 0.17 | `svm\|standard\|SFT\|text_asr` |
| T1 (ASR) | SFT | – | standard | MLP | 0.718 ± 0.057 | 0.45 | 0.79 / 0.65 | 0.16 | `mlp\|standard\|SFT\|text_asr` |
| T1 (ASR) | PFT | – | standard | MLP | 0.735 ± 0.072 | 0.46 | 0.78 / 0.72 | 0.11 | `mlp\|standard\|PFT\|text_asr` |
| T1 (ASR) | PFT | – | standard | LR | 0.697 ± 0.060 | 0.44 | 0.72 / 0.64 | 0.15 | `lr\|standard\|PFT\|text_asr` |
| T1 (ASR) | PFT | – | standard | SVM | 0.694 ± 0.064 | 0.42 | 0.75 / 0.68 | 0.16 | `svm\|standard\|PFT\|text_asr` |
| T1 (ASR) | PFT | – | płeć | LR | 0.693 ± 0.061 | 0.45 | 0.72 / 0.64 | 0.09 | `lr\|gender\|PFT\|text_asr` |
| T1 (ASR) | CTD | – | standard | LR | 0.700 ± 0.057 | 0.40 | 0.78 / 0.60 | 0.20 | `lr\|standard\|CTD\|text_asr` |
| T1 (ASR) | CTD | – | standard | SVM | 0.687 ± 0.058 | 0.39 | 0.78 / 0.59 | 0.24 | `svm\|standard\|CTD\|text_asr` |
| T1 (ASR) | CTD | – | płeć | LR | 0.681 ± 0.060 | 0.36 | 0.78 / 0.60 | 0.10 | `lr\|gender\|CTD\|text_asr` |
| T1 (ASR) | CTD | – | standard | MLP | 0.669 ± 0.069 | 0.35 | 0.73 / 0.60 | 0.14 | `mlp\|standard\|CTD\|text_asr` |
| T1 (ASR, verbatim prompt) | SFT | – | standard | MLP | 0.737 ± 0.056 | 0.46 | 0.81 / 0.65 | 0.15 | `mlp\|standard\|SFT\|text_verbatim` |
| T1 (ASR, verbatim prompt) | SFT | – | standard | SVM | 0.732 ± 0.053 | 0.44 | 0.81 / 0.66 | 0.08 | `svm\|standard\|SFT\|text_verbatim` |
| T1 (ASR, verbatim prompt) | SFT | – | standard | LR | 0.726 ± 0.053 | 0.46 | 0.81 / 0.64 | 0.24 | `lr\|standard\|SFT\|text_verbatim` |
| T1 (ASR, verbatim prompt) | PFT | – | standard | MLP | 0.740 ± 0.062 | 0.44 | 0.76 / 0.74 | 0.22 | `mlp\|standard\|PFT\|text_verbatim` |
| T1 (ASR, verbatim prompt) | PFT | – | standard | LR | 0.711 ± 0.065 | 0.45 | 0.75 / 0.65 | 0.16 | `lr\|standard\|PFT\|text_verbatim` |
| T1 (ASR, verbatim prompt) | PFT | – | standard | SVM | 0.705 ± 0.060 | 0.47 | 0.75 / 0.68 | 0.14 | `svm\|standard\|PFT\|text_verbatim` |
| T1 (ASR, verbatim prompt) | CTD | – | standard | LR | 0.714 ± 0.061 | 0.43 | 0.79 / 0.63 | 0.22 | `lr\|standard\|CTD\|text_verbatim` |
| T1 (ASR, verbatim prompt) | CTD | – | standard | SVM | 0.703 ± 0.066 | 0.41 | 0.79 / 0.61 | 0.27 | `svm\|standard\|CTD\|text_verbatim` |
| T1 (ASR, verbatim prompt) | CTD | – | standard | MLP | 0.692 ± 0.069 | 0.39 | 0.77 / 0.61 | 0.19 | `mlp\|standard\|CTD\|text_verbatim` |
| T1 (manual) | SFT | – | standard | LR | 0.717 ± 0.063 | 0.39 | 0.79 / 0.63 | 0.16 | `lr\|standard\|SFT\|text_manual` |
| T1 (manual) | SFT | – | standard | SVM | 0.714 ± 0.072 | 0.47 | 0.78 / 0.65 | 0.09 | `svm\|standard\|SFT\|text_manual` |
| T1 (manual) | SFT | – | standard | MLP | 0.707 ± 0.065 | 0.43 | 0.76 / 0.65 | 0.16 | `mlp\|standard\|SFT\|text_manual` |
| T1 (manual) | PFT | – | standard | LR | 0.707 ± 0.062 | 0.37 | 0.77 / 0.63 | 0.16 | `lr\|standard\|PFT\|text_manual` |
| T1 (manual) | PFT | – | standard | SVM | 0.698 ± 0.067 | 0.44 | 0.75 / 0.65 | 0.07 | `svm\|standard\|PFT\|text_manual` |
| T1 (manual) | PFT | – | standard | MLP | 0.675 ± 0.054 | 0.37 | 0.75 / 0.63 | 0.14 | `mlp\|standard\|PFT\|text_manual` |
| T1 (manual) | CTD | – | standard | LR | 0.699 ± 0.056 | 0.40 | 0.76 / 0.63 | 0.17 | `lr\|standard\|CTD\|text_manual` |
| T1 (manual) | CTD | – | standard | SVM | 0.687 ± 0.061 | 0.39 | 0.75 / 0.62 | 0.24 | `svm\|standard\|CTD\|text_manual` |
| T1 (manual) | CTD | – | standard | MLP | 0.662 ± 0.081 | 0.35 | 0.70 / 0.60 | 0.15 | `mlp\|standard\|CTD\|text_manual` |
| XLM-R (ASR) | SFT | – | – | fine-tuning | 0.664 ± 0.081 | 0.33 | 0.68 / 0.59 | 0.03 | `tf\|XLM-R\|asr\|SFT` |
| XLM-R (ASR) | PFT | – | – | fine-tuning | 0.645 ± 0.036 | 0.31 | 0.63 / 0.58 | -0.05 | `tf\|XLM-R\|asr\|PFT` |
| XLM-R (ASR) | CTD | – | – | fine-tuning | 0.615 ± 0.049 | 0.20 | 0.49 / 0.59 | -0.18 | `tf\|XLM-R\|asr\|CTD` |
| XLM-R (ASR, verbatim prompt) | SFT | – | – | fine-tuning | 0.680 ± 0.084 | 0.35 | 0.70 / 0.58 | -0.01 | `tf\|XLM-R\|verbatim\|SFT` |
| XLM-R (ASR, verbatim prompt) | PFT | – | – | fine-tuning | 0.704 ± 0.053 | 0.39 | 0.66 / 0.67 | -0.07 | `tf\|XLM-R\|verbatim\|PFT` |
| XLM-R (ASR, verbatim prompt) | CTD | – | – | fine-tuning | 0.579 ± 0.068 | 0.24 | 0.52 / 0.57 | -0.01 | `tf\|XLM-R\|verbatim\|CTD` |
| XLM-R (manual) | SFT | – | – | fine-tuning | 0.773 ± 0.094 | 0.53 | 0.84 / 0.69 | 0.15 | `tf\|XLM-R\|manual\|SFT` |
| XLM-R (manual) | PFT | – | – | fine-tuning | 0.752 ± 0.096 | 0.44 | 0.74 / 0.67 | 0.05 | `tf\|XLM-R\|manual\|PFT` |
| XLM-R (manual) | CTD | – | – | fine-tuning | 0.752 ± 0.018 | 0.37 | 0.73 / 0.69 | -0.00 | `tf\|XLM-R\|manual\|CTD` |
| eGeMAPS (A1) | SFT | – | standard | MLP | 0.623 ± 0.075 | 0.27 | 0.66 / 0.64 | 0.16 | `mlp\|standard\|SFT\|egemaps` |
| eGeMAPS (A1) | SFT | – | płeć | MLP | 0.612 ± 0.079 | 0.26 | 0.64 / 0.63 | 0.15 | `mlp\|gender\|SFT\|egemaps` |
| eGeMAPS (A1) | SFT | – | płeć | LR | 0.594 ± 0.061 | 0.26 | 0.65 / 0.56 | 0.28 | `lr\|gender\|SFT\|egemaps` |
| eGeMAPS (A1) | SFT | – | standard | LR | 0.581 ± 0.059 | 0.24 | 0.64 / 0.57 | 0.28 | `lr\|standard\|SFT\|egemaps` |
| eGeMAPS (A1) | SFT | – | płeć | SVM | 0.566 ± 0.064 | 0.23 | 0.57 / 0.57 | 0.01 | `svm\|gender\|SFT\|egemaps` |
| eGeMAPS (A1) | SFT | – | standard | SVM | 0.544 ± 0.069 | 0.21 | 0.57 / 0.55 | 0.16 | `svm\|standard\|SFT\|egemaps` |
| eGeMAPS (A1) | PFT | – | standard | LR | 0.589 ± 0.061 | 0.25 | 0.59 / 0.61 | 0.18 | `lr\|standard\|PFT\|egemaps` |
| eGeMAPS (A1) | PFT | – | płeć | LR | 0.574 ± 0.069 | 0.23 | 0.56 / 0.59 | -0.03 | `lr\|gender\|PFT\|egemaps` |
| eGeMAPS (A1) | PFT | – | standard | SVM | 0.557 ± 0.079 | 0.23 | 0.57 / 0.54 | 0.23 | `svm\|standard\|PFT\|egemaps` |
| eGeMAPS (A1) | PFT | – | standard | MLP | 0.547 ± 0.065 | 0.16 | 0.54 / 0.56 | 0.18 | `mlp\|standard\|PFT\|egemaps` |
| eGeMAPS (A1) | PFT | – | płeć | MLP | 0.528 ± 0.063 | 0.16 | 0.52 / 0.56 | 0.02 | `mlp\|gender\|PFT\|egemaps` |
| eGeMAPS (A1) | PFT | – | płeć | SVM | 0.501 ± 0.080 | 0.16 | 0.52 / 0.54 | -0.03 | `svm\|gender\|PFT\|egemaps` |
| eGeMAPS (A1) | CTD | – | płeć | LR | 0.632 ± 0.056 | 0.29 | 0.65 / 0.68 | -0.01 | `lr\|gender\|CTD\|egemaps` |
| eGeMAPS (A1) | CTD | – | standard | LR | 0.630 ± 0.057 | 0.28 | 0.62 / 0.68 | 0.12 | `lr\|standard\|CTD\|egemaps` |
| eGeMAPS (A1) | CTD | – | standard | SVM | 0.626 ± 0.057 | 0.28 | 0.64 / 0.61 | 0.24 | `svm\|standard\|CTD\|egemaps` |
| eGeMAPS (A1) | CTD | – | płeć | SVM | 0.618 ± 0.064 | 0.28 | 0.65 / 0.59 | 0.05 | `svm\|gender\|CTD\|egemaps` |
| eGeMAPS (A1) | CTD | – | standard | MLP | 0.610 ± 0.059 | 0.26 | 0.64 / 0.60 | 0.28 | `mlp\|standard\|CTD\|egemaps` |
| eGeMAPS (A1) | CTD | – | płeć | MLP | 0.607 ± 0.081 | 0.26 | 0.64 / 0.61 | -0.01 | `mlp\|gender\|CTD\|egemaps` |
| eGeMAPS (A1, PCA) | SFT | – | standard | MLP | 0.547 ± 0.073 | 0.19 | 0.58 / 0.55 | 0.20 | `mlp\|standard\|SFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | SFT | – | standard | LR | 0.545 ± 0.059 | 0.20 | 0.54 / 0.54 | 0.21 | `lr\|standard\|SFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | SFT | – | standard | SVM | 0.530 ± 0.079 | 0.19 | 0.57 / 0.55 | 0.02 | `svm\|standard\|SFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | SFT | – | płeć | MLP | 0.527 ± 0.079 | 0.19 | 0.56 / 0.53 | 0.03 | `mlp\|gender\|SFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | SFT | – | płeć | LR | 0.525 ± 0.067 | 0.18 | 0.53 / 0.53 | -0.06 | `lr\|gender\|SFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | SFT | – | płeć | SVM | 0.517 ± 0.069 | 0.19 | 0.53 / 0.53 | 0.09 | `svm\|gender\|SFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | PFT | – | standard | LR | 0.604 ± 0.064 | 0.28 | 0.60 / 0.59 | 0.22 | `lr\|standard\|PFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | PFT | – | płeć | LR | 0.559 ± 0.093 | 0.22 | 0.55 / 0.59 | -0.14 | `lr\|gender\|PFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | PFT | – | płeć | MLP | 0.508 ± 0.067 | 0.15 | 0.49 / 0.51 | -0.03 | `mlp\|gender\|PFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | PFT | – | standard | SVM | 0.493 ± 0.067 | 0.14 | 0.53 / 0.44 | 0.27 | `svm\|standard\|PFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | PFT | – | standard | MLP | 0.471 ± 0.075 | 0.11 | 0.47 / 0.43 | 0.22 | `mlp\|standard\|PFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | PFT | – | płeć | SVM | 0.468 ± 0.077 | 0.13 | 0.42 / 0.47 | -0.01 | `svm\|gender\|PFT\|egemaps_pca` |
| eGeMAPS (A1, PCA) | CTD | – | płeć | LR | 0.619 ± 0.056 | 0.27 | 0.59 / 0.65 | -0.15 | `lr\|gender\|CTD\|egemaps_pca` |
| eGeMAPS (A1, PCA) | CTD | – | standard | SVM | 0.617 ± 0.063 | 0.27 | 0.65 / 0.59 | 0.23 | `svm\|standard\|CTD\|egemaps_pca` |
| eGeMAPS (A1, PCA) | CTD | – | standard | LR | 0.617 ± 0.063 | 0.29 | 0.58 / 0.63 | 0.16 | `lr\|standard\|CTD\|egemaps_pca` |
| eGeMAPS (A1, PCA) | CTD | – | płeć | SVM | 0.615 ± 0.061 | 0.27 | 0.65 / 0.58 | 0.08 | `svm\|gender\|CTD\|egemaps_pca` |
| eGeMAPS (A1, PCA) | CTD | – | płeć | MLP | 0.564 ± 0.078 | 0.20 | 0.60 / 0.53 | 0.13 | `mlp\|gender\|CTD\|egemaps_pca` |
| eGeMAPS (A1, PCA) | CTD | – | standard | MLP | 0.548 ± 0.059 | 0.17 | 0.59 / 0.52 | 0.21 | `mlp\|standard\|CTD\|egemaps_pca` |
| eGeMAPS (A1, k best) | SFT | – | płeć | SVM | 0.586 ± 0.059 | 0.29 | 0.62 / 0.57 | 0.05 | `svm\|gender\|SFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | SFT | – | płeć | LR | 0.585 ± 0.057 | 0.26 | 0.62 / 0.58 | 0.01 | `lr\|gender\|SFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | SFT | – | płeć | MLP | 0.569 ± 0.062 | 0.22 | 0.60 / 0.57 | 0.04 | `mlp\|gender\|SFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | SFT | – | standard | LR | 0.565 ± 0.063 | 0.20 | 0.56 / 0.55 | 0.18 | `lr\|standard\|SFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | SFT | – | standard | SVM | 0.561 ± 0.074 | 0.23 | 0.57 / 0.55 | 0.17 | `svm\|standard\|SFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | SFT | – | standard | MLP | 0.553 ± 0.055 | 0.20 | 0.59 / 0.54 | 0.15 | `mlp\|standard\|SFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | PFT | – | standard | LR | 0.582 ± 0.051 | 0.26 | 0.58 / 0.59 | 0.23 | `lr\|standard\|PFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | PFT | – | standard | MLP | 0.579 ± 0.055 | 0.26 | 0.61 / 0.56 | 0.13 | `mlp\|standard\|PFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | PFT | – | standard | SVM | 0.574 ± 0.053 | 0.23 | 0.58 / 0.57 | 0.16 | `svm\|standard\|PFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | PFT | – | płeć | LR | 0.570 ± 0.048 | 0.24 | 0.57 / 0.56 | 0.03 | `lr\|gender\|PFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | PFT | – | płeć | SVM | 0.569 ± 0.049 | 0.24 | 0.59 / 0.56 | -0.01 | `svm\|gender\|PFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | PFT | – | płeć | MLP | 0.561 ± 0.051 | 0.20 | 0.59 / 0.62 | -0.08 | `mlp\|gender\|PFT\|egemaps_sel` |
| eGeMAPS (A1, k best) | CTD | – | standard | SVM | 0.660 ± 0.052 | 0.30 | 0.64 / 0.67 | 0.14 | `svm\|standard\|CTD\|egemaps_sel` |
| eGeMAPS (A1, k best) | CTD | – | standard | LR | 0.658 ± 0.053 | 0.30 | 0.64 / 0.65 | 0.14 | `lr\|standard\|CTD\|egemaps_sel` |
| eGeMAPS (A1, k best) | CTD | – | płeć | LR | 0.651 ± 0.050 | 0.29 | 0.63 / 0.66 | -0.03 | `lr\|gender\|CTD\|egemaps_sel` |
| eGeMAPS (A1, k best) | CTD | – | płeć | SVM | 0.646 ± 0.054 | 0.28 | 0.63 / 0.67 | -0.03 | `svm\|gender\|CTD\|egemaps_sel` |
| eGeMAPS (A1, k best) | CTD | – | standard | MLP | 0.642 ± 0.044 | 0.30 | 0.60 / 0.65 | 0.12 | `mlp\|standard\|CTD\|egemaps_sel` |
| eGeMAPS (A1, k best) | CTD | – | płeć | MLP | 0.620 ± 0.068 | 0.24 | 0.59 / 0.62 | -0.02 | `mlp\|gender\|CTD\|egemaps_sel` |
| eGeMAPS (A1, mean of 3 tasks) | 3 zadania | – | płeć | MLP | 0.621 ± 0.059 | 0.27 | 0.63 / 0.64 | 0.04 | `mlp\|gender\|all\|egemaps_avg` |
| eGeMAPS (A1, mean of 3 tasks) | 3 zadania | – | standard | SVM | 0.613 ± 0.058 | 0.30 | 0.61 / 0.61 | 0.19 | `svm\|standard\|all\|egemaps_avg` |
| eGeMAPS (A1, mean of 3 tasks) | 3 zadania | – | płeć | SVM | 0.607 ± 0.067 | 0.30 | 0.62 / 0.61 | 0.04 | `svm\|gender\|all\|egemaps_avg` |
| eGeMAPS (A1, mean of 3 tasks) | 3 zadania | – | płeć | LR | 0.605 ± 0.063 | 0.26 | 0.65 / 0.58 | 0.04 | `lr\|gender\|all\|egemaps_avg` |
| eGeMAPS (A1, mean of 3 tasks) | 3 zadania | – | standard | LR | 0.605 ± 0.069 | 0.29 | 0.62 / 0.59 | 0.19 | `lr\|standard\|all\|egemaps_avg` |
| eGeMAPS (A1, mean of 3 tasks) | 3 zadania | – | standard | MLP | 0.595 ± 0.054 | 0.23 | 0.58 / 0.65 | 0.05 | `mlp\|standard\|all\|egemaps_avg` |
| timing (A2) | SFT | – | standard | MLP | 0.629 ± 0.067 | 0.30 | 0.68 / 0.60 | 0.16 | `mlp\|standard\|SFT\|timing` |
| timing (A2) | SFT | – | standard | SVM | 0.628 ± 0.051 | 0.33 | 0.66 / 0.59 | 0.11 | `svm\|standard\|SFT\|timing` |
| timing (A2) | SFT | – | standard | LR | 0.616 ± 0.062 | 0.28 | 0.63 / 0.61 | 0.06 | `lr\|standard\|SFT\|timing` |
| timing (A2) | PFT | – | standard | LR | 0.611 ± 0.059 | 0.32 | 0.63 / 0.61 | 0.12 | `lr\|standard\|PFT\|timing` |
| timing (A2) | PFT | – | standard | SVM | 0.607 ± 0.060 | 0.30 | 0.61 / 0.59 | 0.12 | `svm\|standard\|PFT\|timing` |
| timing (A2) | PFT | – | standard | MLP | 0.596 ± 0.064 | 0.26 | 0.59 / 0.55 | 0.06 | `mlp\|standard\|PFT\|timing` |
| timing (A2) | CTD | – | standard | LR | 0.699 ± 0.056 | 0.37 | 0.73 / 0.65 | 0.16 | `lr\|standard\|CTD\|timing` |
| timing (A2) | CTD | – | standard | SVM | 0.690 ± 0.057 | 0.36 | 0.71 / 0.66 | 0.18 | `svm\|standard\|CTD\|timing` |
| timing (A2) | CTD | – | standard | MLP | 0.680 ± 0.062 | 0.35 | 0.67 / 0.65 | 0.19 | `mlp\|standard\|CTD\|timing` |
| timing (A2, verbatim ASR) | SFT | – | standard | SVM | 0.638 ± 0.054 | 0.34 | 0.68 / 0.58 | 0.11 | `svm\|standard\|SFT\|timing_verbatim` |
| timing (A2, verbatim ASR) | SFT | – | standard | LR | 0.611 ± 0.070 | 0.29 | 0.64 / 0.60 | 0.05 | `lr\|standard\|SFT\|timing_verbatim` |
| timing (A2, verbatim ASR) | SFT | – | standard | MLP | 0.611 ± 0.069 | 0.25 | 0.64 / 0.56 | 0.09 | `mlp\|standard\|SFT\|timing_verbatim` |
| timing (A2, verbatim ASR) | PFT | – | standard | LR | 0.620 ± 0.052 | 0.35 | 0.62 / 0.62 | 0.11 | `lr\|standard\|PFT\|timing_verbatim` |
| timing (A2, verbatim ASR) | PFT | – | standard | SVM | 0.619 ± 0.053 | 0.34 | 0.62 / 0.60 | 0.12 | `svm\|standard\|PFT\|timing_verbatim` |
| timing (A2, verbatim ASR) | PFT | – | standard | MLP | 0.613 ± 0.060 | 0.30 | 0.61 / 0.59 | 0.07 | `mlp\|standard\|PFT\|timing_verbatim` |
| timing (A2, verbatim ASR) | CTD | – | standard | LR | 0.699 ± 0.060 | 0.37 | 0.73 / 0.65 | 0.18 | `lr\|standard\|CTD\|timing_verbatim` |
| timing (A2, verbatim ASR) | CTD | – | standard | SVM | 0.691 ± 0.060 | 0.35 | 0.72 / 0.66 | 0.14 | `svm\|standard\|CTD\|timing_verbatim` |
| timing (A2, verbatim ASR) | CTD | – | standard | MLP | 0.679 ± 0.059 | 0.37 | 0.69 / 0.65 | 0.15 | `mlp\|standard\|CTD\|timing_verbatim` |

### A.4 Fuzje 3 zadań i modalności (153)

Kandydaci do modelu końcowego: fuzje *mean* i *mstack* z tekstem z ASR (zwykłym albo z promptem) i skalowaniem po płci (§5). Pozostałe służą do porównań.

| Cechy / model | Zadanie | Fuzja | Skalowanie | Algorytm | AUC ± SD | sens@spec85 | AUC K / M | spec_gap | Nazwa w kodzie |
|---|---|---|---|---|---|---|---|---|---|
| A1+A2 | 3 zadania | mean | standard | LR | 0.660 ± 0.060 | 0.35 | 0.70 / 0.67 | 0.27 | `lr\|standard\|fusion_mean\|audio` |
| A1+A2 | 3 zadania | stack | standard | LR | 0.655 ± 0.060 | 0.31 | 0.67 / 0.68 | 0.24 | `lr\|standard\|fusion_stack\|audio` |
| A1+A2 | 3 zadania | mean | standard | MLP | 0.650 ± 0.069 | 0.33 | 0.70 / 0.65 | 0.32 | `mlp\|standard\|fusion_mean\|audio` |
| A1+A2 | 3 zadania | mean | standard | SVM | 0.645 ± 0.071 | 0.33 | 0.70 / 0.60 | 0.38 | `svm\|standard\|fusion_mean\|audio` |
| A1+A2 | 3 zadania | stack | standard | SVM | 0.631 ± 0.063 | 0.28 | 0.67 / 0.60 | 0.33 | `svm\|standard\|fusion_stack\|audio` |
| A1+A2 | 3 zadania | stack | standard | MLP | 0.627 ± 0.055 | 0.32 | 0.68 / 0.61 | 0.30 | `mlp\|standard\|fusion_stack\|audio` |
| ComParE T | 3 zadania | mean | standard | LR | 0.617 ± 0.051 | 0.30 | 0.64 / 0.60 | 0.22 | `lr\|standard\|fusion_mean\|compare` |
| ComParE | 3 zadania | mean | standard | MLP | 0.597 ± 0.056 | 0.27 | 0.63 / 0.58 | 0.24 | `mlp\|standard\|fusion_mean\|compare` |
| ComParE | 3 zadania | mean | standard | SVM | 0.586 ± 0.075 | 0.25 | 0.63 / 0.57 | 0.21 | `svm\|standard\|fusion_mean\|compare` |
| DistilBERT (ASR) T | 3 zadania | mean | – | fine-tuning | 0.666 ± 0.038 | 0.37 | 0.70 / 0.60 | 0.05 | `tf\|DistilBERT\|asr\|all` |
| DistilBERT (ASR, verbatim prompt) | 3 zadania | mean | – | fine-tuning | 0.681 ± 0.027 | 0.39 | 0.71 / 0.62 | 0.11 | `tf\|DistilBERT\|verbatim\|all` |
| DistilBERT (manual) T | 3 zadania | mean | – | fine-tuning | 0.807 ± 0.054 | 0.57 | 0.83 / 0.74 | 0.05 | `tf\|DistilBERT\|manual\|all` |
| RoBERTa (ASR) T | 3 zadania | mean | – | fine-tuning | 0.686 ± 0.078 | 0.33 | 0.68 / 0.62 | -0.02 | `tf\|RoBERTa\|asr\|all` |
| RoBERTa (ASR, verbatim prompt) | 3 zadania | mean | – | fine-tuning | 0.680 ± 0.064 | 0.41 | 0.71 / 0.63 | 0.09 | `tf\|RoBERTa\|verbatim\|all` |
| RoBERTa (manual) | 3 zadania | mean | – | fine-tuning | 0.786 ± 0.063 | 0.52 | 0.79 / 0.76 | -0.01 | `tf\|RoBERTa\|manual\|all` |
| T1 (ASR) | 3 zadania | mean | standard | MLP | 0.772 ± 0.057 | 0.54 | 0.84 / 0.73 | 0.19 | `mlp\|standard\|fusion_mean\|text_asr` |
| T1 (ASR) | 3 zadania | mean | standard | SVM | 0.769 ± 0.051 | 0.54 | 0.84 / 0.70 | 0.23 | `svm\|standard\|fusion_mean\|text_asr` |
| T1 (ASR) | 3 zadania | mean | standard | LR | 0.766 ± 0.038 | 0.53 | 0.85 / 0.68 | 0.30 | `lr\|standard\|fusion_mean\|text_asr` |
| T1 (ASR) | 3 zadania | stack | standard | MLP | 0.765 ± 0.059 | 0.54 | 0.83 / 0.72 | 0.20 | `mlp\|standard\|fusion_stack\|text_asr` |
| T1 (ASR) | 3 zadania | stack | standard | SVM | 0.764 ± 0.051 | 0.54 | 0.84 / 0.69 | 0.21 | `svm\|standard\|fusion_stack\|text_asr` |
| T1 (ASR) | 3 zadania | mean | płeć | MLP | 0.762 ± 0.055 | 0.53 | 0.82 / 0.74 | 0.16 | `mlp\|gender\|fusion_mean\|text_asr` |
| T1 (ASR) | 3 zadania | mean | płeć | SVM | 0.761 ± 0.055 | 0.56 | 0.83 / 0.69 | 0.14 | `svm\|gender\|fusion_mean\|text_asr` |
| T1 (ASR) | 3 zadania | stack | standard | LR | 0.757 ± 0.043 | 0.52 | 0.85 / 0.67 | 0.29 | `lr\|standard\|fusion_stack\|text_asr` |
| T1 (ASR) | 3 zadania | stack | płeć | MLP | 0.756 ± 0.059 | 0.53 | 0.82 / 0.73 | 0.15 | `mlp\|gender\|fusion_stack\|text_asr` |
| T1 (ASR) | 3 zadania | stack | płeć | SVM | 0.752 ± 0.057 | 0.52 | 0.83 / 0.69 | 0.12 | `svm\|gender\|fusion_stack\|text_asr` |
| T1 (ASR) | 3 zadania | mean | płeć | LR | 0.751 ± 0.052 | 0.52 | 0.84 / 0.68 | 0.14 | `lr\|gender\|fusion_mean\|text_asr` |
| T1 (ASR) | 3 zadania | stack | płeć | LR | 0.743 ± 0.059 | 0.50 | 0.83 / 0.67 | 0.16 | `lr\|gender\|fusion_stack\|text_asr` |
| T1 (ASR) + A1+A2 | 3 zadania | stack | standard | SVM | 0.766 ± 0.043 | 0.53 | 0.84 / 0.70 | 0.33 | `svm\|standard\|fusion_stack\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | mean | standard | SVM | 0.766 ± 0.044 | 0.53 | 0.83 / 0.69 | 0.34 | `svm\|standard\|fusion_mean\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | stack | standard | MLP | 0.761 ± 0.048 | 0.52 | 0.83 / 0.72 | 0.30 | `mlp\|standard\|fusion_stack\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | stack | płeć | MLP | 0.760 ± 0.053 | 0.54 | 0.82 / 0.74 | 0.13 | `mlp\|gender\|fusion_stack\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | mean | płeć | MLP | 0.759 ± 0.049 | 0.53 | 0.81 / 0.75 | 0.14 | `mlp\|gender\|fusion_mean\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | stack | standard | LR | 0.758 ± 0.047 | 0.51 | 0.84 / 0.69 | 0.33 | `lr\|standard\|fusion_stack\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | stack | płeć | SVM | 0.757 ± 0.051 | 0.53 | 0.83 / 0.69 | 0.17 | `svm\|gender\|fusion_stack\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | mean | płeć | SVM | 0.755 ± 0.046 | 0.53 | 0.82 / 0.69 | 0.10 | `svm\|gender\|fusion_mean\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | stack | płeć | LR | 0.746 ± 0.061 | 0.50 | 0.83 / 0.68 | 0.17 | `lr\|gender\|fusion_stack\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | mean | standard | MLP | 0.744 ± 0.056 | 0.50 | 0.81 / 0.72 | 0.31 | `mlp\|standard\|fusion_mean\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | mean | standard | LR | 0.739 ± 0.051 | 0.46 | 0.81 / 0.70 | 0.35 | `lr\|standard\|fusion_mean\|text_asr+audio` |
| T1 (ASR) + A1+A2 | 3 zadania | mean | płeć | LR | 0.732 ± 0.058 | 0.46 | 0.81 / 0.70 | 0.24 | `lr\|gender\|fusion_mean\|text_asr+audio` |
| T1 (ASR) + ComParE | 3 zadania | mean | standard | SVM | 0.763 ± 0.054 | 0.55 | 0.83 / 0.70 | 0.23 | `svm\|standard\|fusion_mean\|text_asr+compare` |
| T1 (ASR) + ComParE | 3 zadania | mean | standard | LR | 0.712 ± 0.052 | 0.42 | 0.77 / 0.67 | 0.35 | `lr\|standard\|fusion_mean\|text_asr+compare` |
| T1 (ASR) + ComParE | 3 zadania | mean | standard | MLP | 0.712 ± 0.056 | 0.45 | 0.79 / 0.68 | 0.34 | `mlp\|standard\|fusion_mean\|text_asr+compare` |
| T1 (ASR) + timing (A2) | 3 zadania | mstack | płeć | MLP | 0.763 ± 0.052 | 0.53 | 0.81 / 0.74 | 0.13 | `mlp\|gender\|fusion_mstack\|text_asr+timing` |
| T1 (ASR) + timing (A2) | 3 zadania | mstack | płeć | SVM | 0.760 ± 0.056 | 0.54 | 0.82 / 0.70 | 0.16 | `svm\|gender\|fusion_mstack\|text_asr+timing` |
| T1 (ASR) + timing (A2) | 3 zadania | mean | płeć | MLP | 0.757 ± 0.050 | 0.52 | 0.81 / 0.74 | 0.12 | `mlp\|gender\|fusion_mean\|text_asr+timing` |
| T1 (ASR) + timing (A2) | 3 zadania | mean | płeć | SVM | 0.754 ± 0.060 | 0.51 | 0.81 / 0.70 | 0.09 | `svm\|gender\|fusion_mean\|text_asr+timing` |
| T1 (ASR) + timing (A2) | 3 zadania | mstack | płeć | LR | 0.752 ± 0.058 | 0.49 | 0.83 / 0.69 | 0.20 | `lr\|gender\|fusion_mstack\|text_asr+timing` |
| T1 (ASR) + timing (A2) | 3 zadania | mean | płeć | LR | 0.746 ± 0.058 | 0.46 | 0.82 / 0.69 | 0.13 | `lr\|gender\|fusion_mean\|text_asr+timing` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1) | 3 zadania | mstack | płeć | MLP | 0.762 ± 0.048 | 0.52 | 0.81 / 0.74 | 0.14 | `mlp\|gender\|fusion_mstack\|text_asr+timing+egemaps` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1) | 3 zadania | mstack | płeć | SVM | 0.759 ± 0.055 | 0.54 | 0.82 / 0.70 | 0.13 | `svm\|gender\|fusion_mstack\|text_asr+timing+egemaps` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1) | 3 zadania | mstack | płeć | LR | 0.754 ± 0.051 | 0.49 | 0.82 / 0.69 | 0.15 | `lr\|gender\|fusion_mstack\|text_asr+timing+egemaps` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1, PCA) | 3 zadania | mstack | płeć | MLP | 0.760 ± 0.049 | 0.52 | 0.82 / 0.74 | 0.12 | `mlp\|gender\|fusion_mstack\|text_asr+timing+egemaps_pca` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1, PCA) | 3 zadania | mstack | płeć | SVM | 0.760 ± 0.056 | 0.54 | 0.82 / 0.70 | 0.15 | `svm\|gender\|fusion_mstack\|text_asr+timing+egemaps_pca` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1, PCA) | 3 zadania | mstack | płeć | LR | 0.748 ± 0.059 | 0.49 | 0.82 / 0.68 | 0.20 | `lr\|gender\|fusion_mstack\|text_asr+timing+egemaps_pca` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1, k best) | 3 zadania | mstack | płeć | MLP | 0.763 ± 0.057 | 0.54 | 0.81 / 0.74 | 0.12 | `mlp\|gender\|fusion_mstack\|text_asr+timing+egemaps_sel` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1, k best) | 3 zadania | mstack | płeć | SVM | 0.757 ± 0.057 | 0.53 | 0.82 / 0.70 | 0.13 | `svm\|gender\|fusion_mstack\|text_asr+timing+egemaps_sel` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1, k best) | 3 zadania | mstack | płeć | LR | 0.749 ± 0.056 | 0.48 | 0.82 / 0.69 | 0.18 | `lr\|gender\|fusion_mstack\|text_asr+timing+egemaps_sel` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1, mean of 3 tasks) | 3 zadania | mstack | płeć | MLP | 0.768 ± 0.053 | 0.53 | 0.82 / 0.74 | 0.14 | `mlp\|gender\|fusion_mstack\|text_asr+timing+egemaps_avg` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1, mean of 3 tasks) | 3 zadania | mstack | płeć | SVM | 0.758 ± 0.054 | 0.53 | 0.82 / 0.70 | 0.15 | `svm\|gender\|fusion_mstack\|text_asr+timing+egemaps_avg` |
| T1 (ASR) + timing (A2) + eGeMAPS (A1, mean of 3 tasks) | 3 zadania | mstack | płeć | LR | 0.742 ± 0.056 | 0.48 | 0.82 / 0.68 | 0.16 | `lr\|gender\|fusion_mstack\|text_asr+timing+egemaps_avg` |
| T1 (ASR, verbatim prompt) | 3 zadania | mean | standard | MLP | 0.786 ± 0.046 | 0.55 | 0.85 / 0.74 | 0.18 | `mlp\|standard\|fusion_mean\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | mean | płeć | MLP | 0.784 ± 0.058 | 0.55 | 0.83 / 0.77 | 0.15 | `mlp\|gender\|fusion_mean\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | stack | płeć | MLP | 0.782 ± 0.060 | 0.55 | 0.83 / 0.76 | 0.15 | `mlp\|gender\|fusion_stack\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | stack | standard | MLP | 0.780 ± 0.049 | 0.54 | 0.85 / 0.73 | 0.24 | `mlp\|standard\|fusion_stack\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | mean | standard | SVM | 0.774 ± 0.044 | 0.54 | 0.84 / 0.69 | 0.24 | `svm\|standard\|fusion_mean\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | mean | płeć | SVM | 0.772 ± 0.052 | 0.54 | 0.84 / 0.70 | 0.16 | `svm\|gender\|fusion_mean\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | mean | standard | LR | 0.768 ± 0.043 | 0.53 | 0.85 / 0.69 | 0.23 | `lr\|standard\|fusion_mean\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | stack | standard | SVM | 0.767 ± 0.045 | 0.53 | 0.83 / 0.68 | 0.24 | `svm\|standard\|fusion_stack\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | stack | płeć | SVM | 0.763 ± 0.054 | 0.53 | 0.84 / 0.69 | 0.15 | `svm\|gender\|fusion_stack\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | stack | standard | LR | 0.762 ± 0.048 | 0.52 | 0.85 / 0.67 | 0.25 | `lr\|standard\|fusion_stack\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | mean | płeć | LR | 0.750 ± 0.057 | 0.52 | 0.84 / 0.69 | 0.12 | `lr\|gender\|fusion_mean\|text_verbatim` |
| T1 (ASR, verbatim prompt) | 3 zadania | stack | płeć | LR | 0.743 ± 0.058 | 0.51 | 0.83 / 0.67 | 0.13 | `lr\|gender\|fusion_stack\|text_verbatim` |
| T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) | 3 zadania | mstack | płeć | MLP | 0.777 ± 0.057 | 0.55 | 0.82 / 0.76 | 0.14 | `mlp\|gender\|fusion_mstack\|text_verbatim+timing_verbatim` |
| T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) | 3 zadania | mstack | płeć | SVM | 0.768 ± 0.054 | 0.53 | 0.83 / 0.70 | 0.17 | `svm\|gender\|fusion_mstack\|text_verbatim+timing_verbatim` |
| T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) | 3 zadania | mean | płeć | MLP | 0.759 ± 0.051 | 0.55 | 0.81 / 0.73 | 0.17 | `mlp\|gender\|fusion_mean\|text_verbatim+timing_verbatim` |
| T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) | 3 zadania | mean | płeć | SVM | 0.754 ± 0.056 | 0.52 | 0.81 / 0.70 | 0.14 | `svm\|gender\|fusion_mean\|text_verbatim+timing_verbatim` |
| T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) | 3 zadania | mstack | płeć | LR | 0.749 ± 0.058 | 0.50 | 0.82 / 0.68 | 0.17 | `lr\|gender\|fusion_mstack\|text_verbatim+timing_verbatim` |
| T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) | 3 zadania | mean | płeć | LR | 0.744 ± 0.059 | 0.47 | 0.81 / 0.68 | 0.13 | `lr\|gender\|fusion_mean\|text_verbatim+timing_verbatim` |
| T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) + eGeMAPS (A1, mean of 3 tasks) ★ | 3 zadania | mstack | płeć | MLP | 0.780 ± 0.059 | 0.56 | 0.83 / 0.77 | 0.20 | `mlp\|gender\|fusion_mstack\|text_verbatim+timing_verbatim+egemaps_avg` |
| T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) + eGeMAPS (A1, mean of 3 tasks) | 3 zadania | mstack | płeć | SVM | 0.765 ± 0.052 | 0.53 | 0.83 / 0.70 | 0.15 | `svm\|gender\|fusion_mstack\|text_verbatim+timing_verbatim+egemaps_avg` |
| T1 (ASR, verbatim prompt) + timing (A2, verbatim ASR) + eGeMAPS (A1, mean of 3 tasks) | 3 zadania | mstack | płeć | LR | 0.738 ± 0.060 | 0.49 | 0.81 / 0.67 | 0.17 | `lr\|gender\|fusion_mstack\|text_verbatim+timing_verbatim+egemaps_avg` |
| T1 (manual) | 3 zadania | mean | standard | SVM | 0.757 ± 0.052 | 0.56 | 0.82 / 0.69 | 0.18 | `svm\|standard\|fusion_mean\|text_manual` |
| T1 (manual) | 3 zadania | mean | standard | LR | 0.753 ± 0.058 | 0.51 | 0.83 / 0.67 | 0.23 | `lr\|standard\|fusion_mean\|text_manual` |
| T1 (manual) | 3 zadania | stack | standard | SVM | 0.747 ± 0.056 | 0.54 | 0.81 / 0.68 | 0.17 | `svm\|standard\|fusion_stack\|text_manual` |
| T1 (manual) | 3 zadania | stack | standard | LR | 0.746 ± 0.062 | 0.48 | 0.82 / 0.66 | 0.27 | `lr\|standard\|fusion_stack\|text_manual` |
| T1 (manual) | 3 zadania | mean | płeć | SVM | 0.742 ± 0.049 | 0.54 | 0.82 / 0.68 | 0.09 | `svm\|gender\|fusion_mean\|text_manual` |
| T1 (manual) | 3 zadania | mean | płeć | LR | 0.742 ± 0.064 | 0.52 | 0.83 / 0.67 | 0.13 | `lr\|gender\|fusion_mean\|text_manual` |
| T1 (manual) | 3 zadania | stack | płeć | LR | 0.735 ± 0.067 | 0.51 | 0.82 / 0.66 | 0.11 | `lr\|gender\|fusion_stack\|text_manual` |
| T1 (manual) | 3 zadania | stack | płeć | SVM | 0.735 ± 0.050 | 0.51 | 0.81 / 0.67 | 0.05 | `svm\|gender\|fusion_stack\|text_manual` |
| T1 (manual) | 3 zadania | mean | standard | MLP | 0.728 ± 0.051 | 0.48 | 0.80 / 0.68 | 0.11 | `mlp\|standard\|fusion_mean\|text_manual` |
| T1 (manual) | 3 zadania | mean | płeć | MLP | 0.718 ± 0.057 | 0.49 | 0.79 / 0.68 | 0.20 | `mlp\|gender\|fusion_mean\|text_manual` |
| T1 (manual) | 3 zadania | stack | standard | MLP | 0.716 ± 0.050 | 0.44 | 0.79 / 0.66 | 0.08 | `mlp\|standard\|fusion_stack\|text_manual` |
| T1 (manual) | 3 zadania | stack | płeć | MLP | 0.707 ± 0.050 | 0.45 | 0.78 / 0.67 | 0.24 | `mlp\|gender\|fusion_stack\|text_manual` |
| T1 (manual) + A1+A2 | 3 zadania | mean | standard | SVM | 0.753 ± 0.048 | 0.53 | 0.82 / 0.69 | 0.28 | `svm\|standard\|fusion_mean\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | stack | standard | SVM | 0.751 ± 0.052 | 0.53 | 0.81 / 0.68 | 0.23 | `svm\|standard\|fusion_stack\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | stack | standard | LR | 0.746 ± 0.060 | 0.49 | 0.82 / 0.68 | 0.29 | `lr\|standard\|fusion_stack\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | mean | płeć | SVM | 0.740 ± 0.044 | 0.52 | 0.82 / 0.68 | 0.18 | `svm\|gender\|fusion_mean\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | stack | płeć | LR | 0.739 ± 0.070 | 0.52 | 0.82 / 0.67 | 0.14 | `lr\|gender\|fusion_stack\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | stack | płeć | SVM | 0.737 ± 0.047 | 0.53 | 0.82 / 0.68 | 0.15 | `svm\|gender\|fusion_stack\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | mean | płeć | MLP | 0.732 ± 0.044 | 0.48 | 0.79 / 0.71 | 0.19 | `mlp\|gender\|fusion_mean\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | mean | standard | LR | 0.730 ± 0.056 | 0.46 | 0.80 / 0.70 | 0.33 | `lr\|standard\|fusion_mean\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | mean | płeć | LR | 0.726 ± 0.056 | 0.47 | 0.81 / 0.69 | 0.23 | `lr\|gender\|fusion_mean\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | stack | płeć | MLP | 0.721 ± 0.056 | 0.46 | 0.79 / 0.68 | 0.21 | `mlp\|gender\|fusion_stack\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | mean | standard | MLP | 0.717 ± 0.046 | 0.46 | 0.79 / 0.69 | 0.29 | `mlp\|standard\|fusion_mean\|text_manual+audio` |
| T1 (manual) + A1+A2 | 3 zadania | stack | standard | MLP | 0.715 ± 0.050 | 0.45 | 0.80 / 0.66 | 0.29 | `mlp\|standard\|fusion_stack\|text_manual+audio` |
| T1 (manual) + timing (A2) | 3 zadania | mstack | płeć | SVM | 0.750 ± 0.051 | 0.53 | 0.81 / 0.69 | 0.12 | `svm\|gender\|fusion_mstack\|text_manual+timing` |
| T1 (manual) + timing (A2) | 3 zadania | mean | płeć | SVM | 0.746 ± 0.055 | 0.53 | 0.80 / 0.70 | 0.09 | `svm\|gender\|fusion_mean\|text_manual+timing` |
| T1 (manual) + timing (A2) | 3 zadania | mstack | płeć | LR | 0.746 ± 0.061 | 0.51 | 0.83 / 0.67 | 0.19 | `lr\|gender\|fusion_mstack\|text_manual+timing` |
| T1 (manual) + timing (A2) | 3 zadania | mean | płeć | LR | 0.742 ± 0.059 | 0.50 | 0.82 / 0.68 | 0.13 | `lr\|gender\|fusion_mean\|text_manual+timing` |
| T1 (manual) + timing (A2) | 3 zadania | mstack | płeć | MLP | 0.726 ± 0.053 | 0.49 | 0.78 / 0.69 | 0.12 | `mlp\|gender\|fusion_mstack\|text_manual+timing` |
| T1 (manual) + timing (A2) | 3 zadania | mean | płeć | MLP | 0.725 ± 0.052 | 0.50 | 0.78 / 0.70 | 0.12 | `mlp\|gender\|fusion_mean\|text_manual+timing` |
| T1 (manual) + timing (A2) + eGeMAPS (A1) | 3 zadania | mstack | płeć | SVM | 0.747 ± 0.050 | 0.54 | 0.81 / 0.69 | 0.14 | `svm\|gender\|fusion_mstack\|text_manual+timing+egemaps` |
| T1 (manual) + timing (A2) + eGeMAPS (A1) | 3 zadania | mstack | płeć | LR | 0.743 ± 0.060 | 0.53 | 0.82 / 0.68 | 0.14 | `lr\|gender\|fusion_mstack\|text_manual+timing+egemaps` |
| T1 (manual) + timing (A2) + eGeMAPS (A1) | 3 zadania | mstack | płeć | MLP | 0.727 ± 0.044 | 0.52 | 0.77 / 0.70 | 0.17 | `mlp\|gender\|fusion_mstack\|text_manual+timing+egemaps` |
| T1 (manual) + timing (A2) + eGeMAPS (A1, PCA) | 3 zadania | mstack | płeć | SVM | 0.748 ± 0.050 | 0.54 | 0.81 / 0.69 | 0.14 | `svm\|gender\|fusion_mstack\|text_manual+timing+egemaps_pca` |
| T1 (manual) + timing (A2) + eGeMAPS (A1, PCA) | 3 zadania | mstack | płeć | LR | 0.740 ± 0.063 | 0.51 | 0.83 / 0.67 | 0.16 | `lr\|gender\|fusion_mstack\|text_manual+timing+egemaps_pca` |
| T1 (manual) + timing (A2) + eGeMAPS (A1, PCA) | 3 zadania | mstack | płeć | MLP | 0.720 ± 0.049 | 0.49 | 0.78 / 0.69 | 0.17 | `mlp\|gender\|fusion_mstack\|text_manual+timing+egemaps_pca` |
| T1 (manual) + timing (A2) + eGeMAPS (A1, k best) | 3 zadania | mstack | płeć | SVM | 0.747 ± 0.054 | 0.54 | 0.80 / 0.69 | 0.08 | `svm\|gender\|fusion_mstack\|text_manual+timing+egemaps_sel` |
| T1 (manual) + timing (A2) + eGeMAPS (A1, k best) | 3 zadania | mstack | płeć | LR | 0.741 ± 0.061 | 0.51 | 0.83 / 0.67 | 0.15 | `lr\|gender\|fusion_mstack\|text_manual+timing+egemaps_sel` |
| T1 (manual) + timing (A2) + eGeMAPS (A1, k best) | 3 zadania | mstack | płeć | MLP | 0.725 ± 0.056 | 0.49 | 0.78 / 0.70 | 0.12 | `mlp\|gender\|fusion_mstack\|text_manual+timing+egemaps_sel` |
| T1 (manual) + timing (A2) + eGeMAPS (A1, mean of 3 tasks) | 3 zadania | mstack | płeć | SVM | 0.747 ± 0.049 | 0.53 | 0.81 / 0.69 | 0.15 | `svm\|gender\|fusion_mstack\|text_manual+timing+egemaps_avg` |
| T1 (manual) + timing (A2) + eGeMAPS (A1, mean of 3 tasks) | 3 zadania | mstack | płeć | LR | 0.734 ± 0.059 | 0.49 | 0.82 / 0.66 | 0.15 | `lr\|gender\|fusion_mstack\|text_manual+timing+egemaps_avg` |
| T1 (manual) + timing (A2) + eGeMAPS (A1, mean of 3 tasks) T | 3 zadania | mstack | płeć | MLP | 0.732 ± 0.048 | 0.48 | 0.79 / 0.70 | 0.12 | `mlp\|gender\|fusion_mstack\|text_manual+timing+egemaps_avg` |
| XLM-R (ASR) T | 3 zadania | mean | – | fine-tuning | 0.688 ± 0.058 | 0.32 | 0.69 / 0.62 | 0.08 | `tf\|XLM-R\|asr\|all` |
| XLM-R (ASR, verbatim prompt) | 3 zadania | mean | – | fine-tuning | 0.686 ± 0.078 | 0.42 | 0.70 / 0.66 | 0.01 | `tf\|XLM-R\|verbatim\|all` |
| XLM-R (manual) | 3 zadania | mean | – | fine-tuning | 0.816 ± 0.053 | 0.57 | 0.84 / 0.75 | 0.09 | `tf\|XLM-R\|manual\|all` |
| eGeMAPS (A1) | 3 zadania | mean | standard | MLP | 0.641 ± 0.057 | 0.31 | 0.68 / 0.65 | 0.22 | `mlp\|standard\|fusion_mean\|egemaps` |
| eGeMAPS (A1) | 3 zadania | mean | standard | LR | 0.637 ± 0.052 | 0.32 | 0.66 / 0.67 | 0.26 | `lr\|standard\|fusion_mean\|egemaps` |
| eGeMAPS (A1) | 3 zadania | stack | standard | LR | 0.626 ± 0.051 | 0.28 | 0.63 / 0.66 | 0.22 | `lr\|standard\|fusion_stack\|egemaps` |
| eGeMAPS (A1) | 3 zadania | mean | standard | SVM | 0.623 ± 0.070 | 0.30 | 0.67 / 0.59 | 0.34 | `svm\|standard\|fusion_mean\|egemaps` |
| eGeMAPS (A1) | 3 zadania | stack | standard | MLP | 0.618 ± 0.051 | 0.27 | 0.66 / 0.62 | 0.24 | `mlp\|standard\|fusion_stack\|egemaps` |
| eGeMAPS (A1) | 3 zadania | stack | standard | SVM | 0.617 ± 0.049 | 0.26 | 0.64 / 0.61 | 0.29 | `svm\|standard\|fusion_stack\|egemaps` |
| eGeMAPS (A1, PCA) | 3 zadania | mean | standard | LR | 0.613 ± 0.060 | 0.34 | 0.59 / 0.62 | 0.29 | `lr\|standard\|fusion_mean\|egemaps_pca` |
| eGeMAPS (A1, PCA) | 3 zadania | mean | standard | SVM | 0.602 ± 0.063 | 0.28 | 0.66 / 0.56 | 0.35 | `svm\|standard\|fusion_mean\|egemaps_pca` |
| eGeMAPS (A1, PCA) | 3 zadania | mean | płeć | SVM | 0.591 ± 0.071 | 0.25 | 0.63 / 0.56 | 0.15 | `svm\|gender\|fusion_mean\|egemaps_pca` |
| eGeMAPS (A1, PCA) | 3 zadania | mean | płeć | LR | 0.588 ± 0.059 | 0.26 | 0.57 / 0.60 | -0.03 | `lr\|gender\|fusion_mean\|egemaps_pca` |
| eGeMAPS (A1, PCA) | 3 zadania | mean | płeć | MLP | 0.546 ± 0.079 | 0.19 | 0.58 / 0.54 | 0.00 | `mlp\|gender\|fusion_mean\|egemaps_pca` |
| eGeMAPS (A1, PCA) | 3 zadania | mean | standard | MLP | 0.542 ± 0.086 | 0.21 | 0.58 / 0.51 | 0.22 | `mlp\|standard\|fusion_mean\|egemaps_pca` |
| eGeMAPS (A1, k best) | 3 zadania | mean | standard | SVM | 0.627 ± 0.044 | 0.34 | 0.61 / 0.63 | 0.15 | `svm\|standard\|fusion_mean\|egemaps_sel` |
| eGeMAPS (A1, k best) | 3 zadania | mean | płeć | SVM | 0.626 ± 0.041 | 0.33 | 0.63 / 0.63 | -0.08 | `svm\|gender\|fusion_mean\|egemaps_sel` |
| eGeMAPS (A1, k best) | 3 zadania | mean | płeć | LR | 0.616 ± 0.052 | 0.30 | 0.61 / 0.62 | -0.01 | `lr\|gender\|fusion_mean\|egemaps_sel` |
| eGeMAPS (A1, k best) | 3 zadania | mean | standard | MLP | 0.609 ± 0.048 | 0.27 | 0.62 / 0.61 | 0.22 | `mlp\|standard\|fusion_mean\|egemaps_sel` |
| eGeMAPS (A1, k best) | 3 zadania | mean | standard | LR | 0.608 ± 0.043 | 0.31 | 0.60 / 0.61 | 0.16 | `lr\|standard\|fusion_mean\|egemaps_sel` |
| eGeMAPS (A1, k best) | 3 zadania | mean | płeć | MLP | 0.600 ± 0.061 | 0.29 | 0.62 / 0.64 | -0.04 | `mlp\|gender\|fusion_mean\|egemaps_sel` |
| timing (A2) | 3 zadania | mean | standard | LR | 0.698 ± 0.062 | 0.35 | 0.73 / 0.66 | 0.21 | `lr\|standard\|fusion_mean\|timing` |
| timing (A2) | 3 zadania | stack | standard | LR | 0.696 ± 0.059 | 0.36 | 0.73 / 0.66 | 0.20 | `lr\|standard\|fusion_stack\|timing` |
| timing (A2) | 3 zadania | stack | standard | SVM | 0.692 ± 0.053 | 0.39 | 0.72 / 0.66 | 0.17 | `svm\|standard\|fusion_stack\|timing` |
| timing (A2) | 3 zadania | mean | standard | SVM | 0.691 ± 0.051 | 0.40 | 0.72 / 0.66 | 0.18 | `svm\|standard\|fusion_mean\|timing` |
| timing (A2) | 3 zadania | mean | standard | MLP | 0.674 ± 0.062 | 0.38 | 0.71 / 0.64 | 0.24 | `mlp\|standard\|fusion_mean\|timing` |
| timing (A2) | 3 zadania | stack | standard | MLP | 0.672 ± 0.052 | 0.36 | 0.69 / 0.64 | 0.26 | `mlp\|standard\|fusion_stack\|timing` |
| timing (A2, verbatim ASR) | 3 zadania | mean | standard | LR | 0.700 ± 0.053 | 0.37 | 0.73 / 0.66 | 0.17 | `lr\|standard\|fusion_mean\|timing_verbatim` |
| timing (A2, verbatim ASR) | 3 zadania | mean | standard | SVM | 0.696 ± 0.049 | 0.41 | 0.73 / 0.66 | 0.22 | `svm\|standard\|fusion_mean\|timing_verbatim` |
| timing (A2, verbatim ASR) | 3 zadania | mean | standard | MLP | 0.667 ± 0.055 | 0.39 | 0.71 / 0.64 | 0.19 | `mlp\|standard\|fusion_mean\|timing_verbatim` |
<!-- APPENDIX-A-END -->
