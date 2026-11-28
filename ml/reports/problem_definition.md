# Definicja problemu ML i metryki – moduł analizy głosu (SCRUM-212)

> Zbiór: **PROCESS-2**. 
> Wejście: **transkrypt + cechy audio**.
>
> Ten dokument opisuje plan sprzed eksperymentów. Ostateczny model (MLP, normalizacja po płci, fuzja *mstack* tekstu, cech czasowych i eGeMAPS) jest w `model_comparison.md`. W aplikacji nie ma alertów ani progu: wynik modelu jest pokazywany tylko względem normy osobistej seniora (`caregiver_indicators.md`).

## TL;DR
- **Zadanie:** klasyfikacja binarna per osoba: zdrowy (HC) vs zaburzenia poznawcze (MCI + demencja).
- **Wyjście:** prawdopodobieństwo 0–1. W aplikacji to wejście do analizy normy osobistej, nie diagnoza.
- **Dane wejściowe:** 3 zadania (SFT, PFT, CTD). Cechy z transkryptu i z audio.
- **Model:** osobne modele na transkrypt i audio, per zadanie, późna fuzja.
- **Metryki:** ROC-AUC, macro-F1, sensitivity, specificity, bootstrap 95% CI.
- **Walidacja:** 5-fold StratifiedGroupKFold na train, test (80 osób) raz na koniec.
- **Oczekiwania:** wyniki zbliżone do literatury, ale z cechami przenośnymi na polski.

## 1. Zadanie

| | |
|---|---|
| Etykieta 0 | HC – zdrowi (200 osób) |
| Etykieta 1 | MCI lub demencja (150 + 50 = 200 osób) |
| Wyjście | P(klasa 1) ∈ [0, 1] |

- Prawdopodobieństwo to pewność modelu, nie stopień zaawansowania choroby.
- W dashboardzie patrzymy na zmianę wyniku u danej osoby w czasie, nie na wartość bezwzględną.

## 2. Pipeline

Dla każdej osoby mamy 3 nagrania: SFT, PFT i CTD. Każde nagranie przechodzi kroki 1–3 osobno.

**1. Wykrywanie mowy (VAD)**
- **VAD** (Voice Activity Detection) to model, który dla każdego fragmentu nagrania mówi: „tu jest mowa” albo „tu jest cisza”.
- Używamy **Silero VAD** (ten sam co w PROCESS-2).
- Z jego wyników liczymy **cechy czasowe A2**: pauzy, odsetek ciszy, tempo mowy.

**2. Cechy akustyczne**
- **openSMILE** wylicza z nagrania zestaw **eGeMAPS**, czyli **cechy A1**: wysokość i głośność głosu, barwę, drżenie itp.

**3. Transkrypcja i cechy z tekstu**
- **WhisperX** zamienia nagranie na tekst ze znacznikiem czasu każdego słowa.
- Z transkryptu liczymy **cechy T1**: poprawne słowa, powtórzenia itp.
- Dla porównania liczymy te same cechy z **ręcznego transkryptu** z PROCESS-2 (górna granica).

**4. Modele per zadanie**
- Dla każdego zadania trenujemy 2 modele: **tekstowy** (na T1) i **audio** (na A1 + A2).
- 3 zadania × 2 modele = **6 prawdopodobieństw** na osobę.

**5. Model łączący (późna fuzja)**
- Model dostaje 6 prawdopodobieństw i zwraca jedno: **P(zaburzenia)**.

```
nagranie ──┬─ 1. VAD ─────────► cechy A2 ──┐
           ├─ 2. openSMILE ───► cechy A1 ──┴─► model audio ──┐
           └─ 3. WhisperX ────► cechy T1 ─────► model tekst ─┤
                                                             │  × 3 zadania
                                    6 prawdopodobieństw ◄────┘
                                            │
                                 5. model łączący ─► P(zaburzenia)
```

## 3. Transkrypcja

- **ASR:** Automatic Speech Recognition.
- **Whisper:** otwarty model ASR od OpenAI. Enkoder zamienia dźwięk na wektory, dekoder generuje z nich tekst.
- **faster-whisper:** ten sam Whisper, ~4× szybszy, działa lokalnie, bez wysyłania audio na zewnątrz.
- **WhisperX:** Whisper + dokładne znaczniki czasu każdego słowa + VAD przed transkrypcją (mniej halucynacji na ciszy).

- Trenujemy i raportujemy **2 warianty**:
  - **ręczny transkrypt**: górna granica, porównywalna z PROCESS-2
  - **WhisperX large-v3**: tak, jak będzie w produkcji
- W PROCESS-2 Whisper medium miał WER (Word Error Rate) ~40%, a Wav2Vec 2.0 ~60%. WER jest częściowo zawyżony, bo ręczne transkrypty zawierają „eee”, „yyyy” i oznaczenia mówców.
- Whisper wygładza mowę: pomija „yyy”, część powtórzeń i urwane słowa.
- Z ręcznych transkryptów usuwamy wypowiedzi prowadzącego.

## 4. Cechy z transkryptu

### T1: cechy własne
Interpretowalne i przenośne na polski.

#### Fluencja (SFT: zwierzęta, PFT: litera P)

| Cecha | Definicja |
|---|---|
| Poprawne słowa | Unikalne słowa z kategorii albo na literę, bez powtórzeń i wtrąceń. |
| Powtórzenia | To samo słowo powiedziane ponownie |
| Wtrącenia | Słowo spoza kategorii albo na inną literę |
| Klastry i przełączenia | Ciągi słów z jednej podkategorii i liczba zmian podkategorii (w PFT: te same 2 pierwsze litery, rymy) |
| Przebieg w czasie | Liczba słów w odcinkach 0–15, 15–30, 30–45 i 45–60 s; czas do 1. słowa; średnia przerwa między słowami |
| Odległość semantyczna | Podobieństwo embeddingów kolejnych słów |

#### Opis obrazka (CTD)

| Cecha | Definicja |
|---|---|
| Jednostki informacyjne | Ile z elementów obrazka padło (chłopiec, taboret, kobieta, woda…) |
| Efektywność | Jednostki informacyjne na słowo i na minutę |
| Informatywność | Podobieństwo embeddingu opisu do wzorcowego opisu |
| Różnorodność słownictwa | MATTR (moving-average type-token ratio): jak bardzo różnorodnych słów ktoś używa. |
| Części mowy | Odsetek zaimków, rzeczowników i czasowników |
| Długość i składnia | Liczba słów, średnia długość zdania |
| Wypełniacze | „yyy”, „eee” (ostrożnie, bo Whisper je pomija) |

### T2: angielski transformer
- DistilBERT lub RoBERTa dotrenowany (fine-tuning) na transkryptach do klasyfikacji zdrowy/chory.
- To te same modele co w tab. 7 PROCESS-2.
- Jest to dla nas tylko punkt odniesienia, bo działa tylko po angielsku.
- Jego wynik pokazuje, ile da się wyciągnąć z angielskiego tekstu i ile tracimy, wybierając przenośne cechy T1.

### T3, wielojęzyczny transformer
- XLM-R ma wspólną przestrzeń znaczeń dla ~100 języków, więc transfer EN → PL jest możliwy.
- Taki transfer zwykle traci na jakości - do przetestowania.

## 5. Cechy audio

| Zestaw | Cechy | Narzędzie |
|---|---|---|
| **A1: eGeMAPS** | 88 różnorodnych cech | **openSMILE** |
| **A2: czasowe** | liczba pauz, średnia i mediana pauzy, odsetek ciszy, pauzy > 2 s, czas do startu wypowiedzi, tempo mowy | **Silero VAD** + znaczniki czasu z WhisperX |
| **A3: embeddingi** (na później) | uśrednione w czasie wektory z enkodera Whispera, jeden wektor na nagranie. | **enkoder Whispera** (WhisperX) |

## 6. Model i fuzja

- **Późna fuzja:**
  - na każde zadanie osobny model tekstowy i osobny model audio, razem 6 prawdopodobieństw
  - model łączący (wstępny wybór to regresja logistyczna) robi z nich wynik końcowy
- Dlaczego:
  - mniejsze ryzyko przeuczenia przy 320 osobach
  - działa, gdy jedna modalność zawiedzie
  - widać wkład każdego zadania i modalności
- Modele bazowe do przetestowania: regresja logistyczna, SVM, ewentualnie XGBoost. Deep learning tylko do ekstrakcji (ASR, embeddingi) i do T2.

## 7. Metryki

### Podstawa: confusion matrix
Klasa pozytywna (positive) to „zaburzenia”. Model daje prawdopodobieństwo. Wybieramy **próg** (np. 0.5): powyżej progu klasyfikujemy jako „zaburzenia”, poniżej jako „zdrowy”. Każdą osobę wpisujemy wtedy do jednej z 4 kratek:

| | Model: zaburzenia | Model: zdrowy |
|---|---|---|
| **Naprawdę zaburzenia** | **TP** (true positive): trafnie wykryty | **FN** (false negative): przeoczony |
| **Naprawdę zdrowy** | **FP** (false positive): fałszywy alarm | **TN** (true negative): trafnie uznany za zdrowego |

Wszystkie metryki poniżej oprócz ROC-AUC liczymy z tych 4 liczb.

### Sensitivity (recall)
- **Co mierzy:** jaki odsetek osób z zaburzeniami model wykrył.
- **Wzór:** TP / (TP + FN)
- **Przykład:** 40 chorych w teście, model wykrył 32 → sensitivity = 0.80.
- **Po co nam:** mierzy przeoczenia, czyli fałszywe poczucie bezpieczeństwa.
- **Uwaga:** sama w sobie nic nie znaczy, bo model „wszyscy chorzy” ma sensitivity = 1.0. Zawsze podajemy ją razem ze specificity.

### Specificity
- **Co mierzy:** jaki odsetek zdrowych model poprawnie uznał za zdrowych.
- **Wzór:** TN / (TN + FP)
- **Przykład:** 40 zdrowych, model zaalarmował 6 → specificity = 34/40 = 0.85.
- **Po co nam:** 1 − specificity to odsetek fałszywych alarmów. Fałszywy alarm wywołuje u seniora lęk, więc chcemy specificity wysoką.
- **Uwaga:** model „wszyscy zdrowi” ma specificity = 1.0. Podajemy ją razem z sensitivity.

### Macro-F1
- **Co mierzy:** jak dobrze model radzi sobie **z każdą klasą osobno**, przy ustalonym progu (0.5).
- **Jak liczymy:**
  1. **Precision** dla klasy = jaki odsetek osób przypisanych do klasy faktycznie do niej należy. Dla klasy „zaburzenia”: TP / (TP + FP).
  2. **F1** dla klasy = 2 · precision · recall / (precision + recall). Średnia harmoniczna, więc wynik jest wysoki tylko wtedy, gdy oba składniki są wysokie.
  3. Liczymy F1 dla klasy „zaburzenia” i dla klasy „zdrowy”.
  4. **Macro-F1** = średnia z tych dwóch F1 (każda klasa ma taką samą wagę).
- **Po co nam:** **tej metryki używa PROCESS-2** (tab. 7), więc możemy porównać wyniki wprost.
- **Wady:** zależy od wybranego progu. Nie mówi, jak model działa przy innym progu.

### ROC-AUC (główna metryka)
- **Co mierzy:** jak dobrze model **porządkuje** ludzi, czyli czy chorzy dostają wyższe wyniki niż zdrowi, niezależnie od progu.
- **Jak liczymy:**
  1. Przesuwamy próg od 1 do 0 i dla każdego progu liczymy sensitivity i 1 − specificity.
  2. Rysujemy te punkty, oś X = 1 − specificity, oś Y = sensitivity. To krzywa ROC.
  3. AUC = pole pod tą krzywą.
- **Interpretacja:** AUC = prawdopodobieństwo, że losowo wybrana osoba z zaburzeniami dostanie wyższy wynik niż losowo wybrana osoba zdrowa.
  - 0.5 = losowo
  - 1.0 = idealnie
  - ~0.7 = umiarkowanie
  - ≥ 0.8 = dobrze
- **Po co nam:**
  - nasz wynik jest ciągły, a norma osobista korzysta z całej skali, nie z jednego progu
  - liczy się więc ranking, a nie konkretny próg
  - jest standardem w literaturze (Rezaii, Farahani, Tsoi), więc też pozwala na porównania
- **Wady:** uśrednia jakość po wszystkich progach, także tych, których nigdy nie użyjemy (np. specificity 0.3).
- **Używamy jej do wyboru modelu** w walidacji krzyżowej.

### Sensitivity @ specificity ≥ 0.85 (metryka produktowa)
- **Co mierzy:** ilu chorych wykryjemy, jeśli dopuścimy **najwyżej 15% fałszywych alarmów**.
- **Jak liczymy:**
  1. Na zbiorze treningowym (z predykcji out-of-fold) wybieramy najniższy próg, przy którym specificity ≥ 0.85.
  2. Z tym progiem liczymy sensitivity na teście.
  3. Próg wybieramy na treningu, nie na teście, żeby nie zawyżyć wyniku.
- **Po co nam:**
  - odpowiada temu, jak działa alert w apce
  - mówi więcej niż AUC w tym jednym, ważnym dla nas obszarze krzywej
  - pozwala porównać się z testami klinicznymi, które podaje się jako parę sensitivity/specificity (Tsoi 2015)
- **Wady:** przy 80 osobach (~40 zdrowych) jeden zdrowy więcej lub mniej zmienia specificity o 0.025, więc wynik jest niestabilny. Tym bardziej potrzebne są CI.

### Pomocniczo: confusion matrix, sensitivity i specificity per płeć
- **Confusion matrix** pokazuje, jakie błędy model robi, a nie tylko ile.
- **Per płeć:** w PROCESS-2 w grupie z demencją jest 70% mężczyzn. Sprawdzamy, czy model nie działa gorzej dla kobiet. **Raportujemy różnicę bez narzucania progu.**


### Bootstrap 95% CI
- **Problem:** test to 80 osób, czyli jedna losowa próbka. Inne 80 osób dałoby inny wynik.
  - Przy accuracy 0.80: SE = √(0.8·0.2/80) ≈ 0.045, więc **CI ≈ 0.71–0.89**.
- **Bez CI nie wiadomo, czy różnica jest prawdziwa:**
- **Jak liczymy:**
  1. Losujemy 80 osób z testu **ze zwracaniem**.
  2. Liczymy metrykę.
  3. Powtarzamy 2000 razy.
  4. 95% CI to percentyle 2.5 i 97.5.
- **Porównanie dwóch modeli:** bootstrap **różnicy** metryk liczony na tych samych losowaniach osób. Jeśli CI różnicy nie obejmuje 0, różnica jest istotna.

### Podsumowanie metryk

| Metryka | Rola |
|---|---|
| **ROC-AUC** | główna, wybór modelu |
| **Macro-F1** (próg 0.5) | porównanie z PROCESS-2 |
| **Sensitivity @ specificity ≥ 0.85** | produktowa |
| Sensitivity, specificity, confusion matrix | pomocnicze, także per płeć |
| Bootstrap 95% CI | przy każdej metryce |

## 8. Walidacja

- **Test (80 osób)** odkładamy. Używamy go **raz**, na końcu.
- Na train (320 osób): **5-fold StratifiedGroupKFold**, powtórzony z 5 seedami.
  - **Stratified** po 3 klasach, mimo zadania binarnego, żeby 50 osób z demencją rozłożyło się równo.
  - **Group** po osobie. Przy 1 wierszu na osobę jest to spełnione automatycznie, zostawiamy jako zabezpieczenie.
  - Strojenie hiperparametrów robimy w **zagnieżdżonej CV**.
- Co daje K-Fold:
  1. wybór modelu bez zużywania testu
  2. stabilniejsza ocena niż jeden podział
  3. wykorzystanie wszystkich danych treningowych
  4. rozrzut między foldami pokazuje stabilność modelu
  5. predykcje **out-of-fold** do uczenia modelu łączącego i wyboru progu
- **Bez wycieków:**
  - skalowanie, selekcja cech i strojenie robimy wewnątrz foldu
  - **MMSE i MoCA nie są cechami**

## 9. Punkty odniesienia

1. Klasyfikator losowy lub większościowy.
2. **Model tylko na wieku i płci.** Jeśli nasz model go nie przebija, uczy się demografii, a nie mowy. U Tran 2026 wiek był wysoko w SHAP. W PROCESS-2 70% grupy z demencją to mężczyźni.
3. **T2 (angielski transformer)** na naszych danych i podziałach.
4. Wyniki PROCESS-2, tab. 7.

## 10. Wyniki w literaturze

Nie narzucamy sobie konkretnych progów. **Chcemy wyników zbliżonych do literatury**, ale z cechami przenośnymi na polski. Wyniki z różnych zbiorów i zadań **nie są wprost porównywalne**. Dokładnie porównywalny jest tylko PROCESS-2.

**PROCESS-2, tab. 7 (2-way, macro-F1, ten sam zbiór i podział):**

| Konfiguracja | Macro-F1 |
|---|---|
| Wszystkie zadania, ręczny transkrypt, DistilBERT | **0.85** (najlepszy) |
| Wszystkie zadania, Whisper medium, DistilBERT | **0.80** (realistyczny wariant z ASR) |
| Wszystkie zadania, ręczny transkrypt, regresja logistyczna | 0.75 |
| Sama akustyka (ComParE), najlepsze zadanie (CTD, MLP) | 0.70 |
| Sama akustyka, wszystkie zadania | 0.60–0.62 |

**Inne prace (tylko orientacyjnie):**

| Praca | Dane | Wynik |
|---|---|---|
| [Farahani 2026](https://arxiv.org/abs/2607.10168) | Cookie Theft, Pitt (EN), sama akustyka, SVM | ROC-AUC 0.67 (średnia z 30 podziałów) |
| [El Hallani 2026](https://link.springer.com/article/10.1007/s11042-026-21976-2) | ADReSS (EN) / ADReSS-M (GR), sama akustyka | accuracy ~0.90 |
| [Rezaii 2025](https://www.nature.com/articles/s44400-025-00040-0) | opowiadanie (EN), MCI vs zdrowi | ROC-AUC 0.95 (cechy, XGBoost), 0.99 (RoBERTa) |

**Na co patrzymy w raporcie z wyników:**
- jak blisko jesteśmy wyniku PROCESS-2 dla Whispera (0.80) i ręcznego transkryptu (0.85)
- ile tracimy względem T2 (koszt przenośności)
- ile tracimy przy przejściu z ręcznego transkryptu na WhisperX (w PROCESS-2 0.05)
- czy jesteśmy istotnie lepsze od modelu demograficznego (bootstrap różnicy)

## 11. Ograniczenia PROCESS-2

1. **Jeden pomiar na osobę.** Zbiór uczy odróżniać *różnych ludzi*, a Grandly ma wykrywać *zmianę u tej samej osoby*. Nie sprawdzimy powtarzalności cech ani efektu nauczenia się zadań.
2. **Inny język.** Nagrania są angielskie (UK), aplikacja będzie polska. Cechy tekstowe zależą od języka (kategorie, litera P, słownictwo opisu), a akustyczne mogą się różnić dźwiękiem i tempem.
3. **Inne warunki nagrania.** Nagrania z ośrodków i zdalne, znormalizowane (16 kHz, −23 LUFS). U nas: różne telefony, domowy hałas. Model może nauczyć się „brzmienia PROCESS-2” zamiast objawów.
4. **Inna sytuacja badania.** W PROCESS-2 był prowadzący, a część osób potrzebowała pomocy. U nas senior ćwiczy sam, z instrukcją TTS. Zachowanie może być inne, np. dłuższe pauzy bez zachęty.
5. **Mała grupa z demencją, niejednorodne MCI.** 50 osób z demencją (~10 w teście). MCI ma różne przyczyny.
6. **Zaburzenia demograficzne.** Więcej mężczyzn w grupie z demencją, różnice wieku między grupami. Model może uczyć się demografii.
7. **Mały test.** 80 osób daje CI rzędu ±0.08–0.09. Drobnych różnic między modelami nie rozstrzygniemy.
