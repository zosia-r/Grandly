# PROCESS-2 raport

> na podstawie: *PROCESS-2: A Benchmark Speech Corpus for Early Cognitive Impairment Detection*, arXiv 2605.14888 (maj 2026) 
> kod: https://github.com/CognoSpeak/PROCESS-2 (Apache 2.0, można reużywać)

---

## 0. TL;DR

- 400 osób:
  - 200 HC (Healthy Control)
  - 150 MCI (Mild Cognitive Impairment)
  - 50 dementia
- każda osoba robi 3 konkretne zadania sprawdzające różne aspekty
- 1200 nagrań, brytyjski angielski, nagrywane w domu na własnym sprzęcie
- predefiniowany train/test split 80/20
- mamy do dyspozycji **pliki audio** oraz **manualne transkrypty**
- **tekst >> audio**
- klasyfikacja 2 klasowa daje zdecydowanie lepsze wyniki niż 3 klasowa
- najlepsze wyniki daje DistilBERT/RoBERTa na transkrypcjach (macro F1 0.85)


---

## 1. Źródło danych

- rozmowy nagrywane przez platformę CognoMemory w domach badanych - dla nas plus, bo dużo innych datasetów było nagrywanych w "sterylnych" warunkach
- identyczne instrukcje dla każdego badanego
- jedna sesja na osobę - dla nas minus, bo chciałyśmy pokazywać trend w czasie
- każda osoba została zdiagnozowana przez lekarza, niezależnie od wyników w datasecie
- pacjenci i ochotnicy z UK - może być problem z akcentem

---

## 2. Zbiór danych

### Zadania każdego z badanych
| | co robi uczestnik | czas | co bada |
|---|---|---|---|
| **SFT** – Semantic Fluency | wymień jak najwięcej zwierząt | 60 s | pamięć semantyczna, dostęp do słownika, przeszukiwanie (executive search) |
| **PFT** – Phonemic Fluency | słowa na literę „P” | 60 s | kontrola wykonawcza, wydobywanie fonologiczne, elastyczność poznawcza |
| **CTD** – Cookie Theft Description | opisz skomplikowany obrazek | bez limitu, zwykle 60–75 s | mowa narracyjna, organizacja wypowiedzi, pragmatyka |

### Struktura plików
```
PROCESS-2/
├── PROCESS-2_rec_XXX/
│   ├── PROCESS-2_rec_XXX_SFT.wav / .txt
│   ├── PROCESS-2_rec_XXX_PFT.wav / .txt
│   └── PROCESS-2_rec_XXX_CTD.wav / .txt
└── meta-info.csv
```
- metadane: `IDs`, `diagnosis` (Dementia/MCI/HC), `age`, `gender`, `MMSE` (Mini-Mental State Examination), `Split` (Train/Test)
- 2.45 GB

### Audio
- wszystko przekonwertowane do `.wav`
- resaplowane 44.1 kHz -> 16 kHz, głośność znormalizowana
- średnio 62.9 s ± 22.9 s na nagranie

### Transkrypty
- ręczne, robione przez kilku transkrybentów
- **niekonsekwentne:** tylko *niektóre* mają oznaczenia mówcy (`Pat:`, `Oth:`) i anotacje pauz (`(2 seconds)`)
- **w nagraniach zostały głosy osób pomagających**

### Podział
| | Dementia | MCI | HC | razem |
|---|---|---|---|---|
| train | 40 | 120 | 160 | 320 |
| test | 10 | 30 | 40 | 80 |

---

## 3. Statystyka (:sob:)

### Wiek
- średnio ~72 lata, grupy porównywalne
- korelacja wiek–diagnoza r = 0.01 -> słaba zależność
- wiek–MMSE r = -0.29 -> starsi mają trochę niższe MMSE

### Płeć
- dementia: 70% mężczyzn (35/15)
- trzeba uważać, żeby model z głosu się nie nauczył męski głos = demencja

### MMSE
- HC mają najwyższe MMSE
- rozkład u dementia jest najszerszy, ciągnie się po całej skali
- MMSE jest tylko dla 44% osób, a w HC tylko dla 12%
- nie ma sensu tego uwzględniać, bo my nie będziemy mieć takich danych

### Czas trwania
- statystycznie nieistotne różnice w czasie trwania między grupami badanych

---

## 4. Benchmark

### Słowniczek
- **acoustic (Acous.)** = **jak** ktoś mówi. tu: zestaw *ComParE*(~6 tys. cech: wysokość głosu, energia,jakość głosu…) liczony prosto z `.wav`. niezależny od języka
- **linguistic (Ling.)** = **co** ktoś mówi. model dostaje tekst transkrypcji. trzy źródła tekstu:
  - **Manual** = ręczne transkrypty, osiągają najlepsze wyniki, ale u nas nie ma na to szans
  - **ASR Whisper** = automatyczna transkrypcja
  - **ASR Wav2Vec 2.0** = automatyczna transkrypcja, daje troszkę lepsze wyniki
- **2w** = 2-way: chorzy (MCI + dementia = 200) vs zdrowi (200). **3w** = 3-way: dementia vs MCI vs HC
- **Fluency** = SFT + PFT razem, **ALL** = wszystkie 3 zadania razem
- **macro F1:**
  - F1 dla jednej klasy = średnia harmoniczna precision (ile z oznaczonych jako X to faktycznie X) i recall (ile prawdziwych X model złapał)
  - **macro** = liczymy F1 osobno dla każdej klasy i robimy zwykłą średnią (każda klasa waży tyle samo), niezależnie od liczności
  - punkt odniesienia: model, który zawsze mówi „HC”, ma macro F1 ≈ 0.33 (2w) / ≈ 0.22 (3w). zgadywanie losowe ≈ 0.5 (2w) / ≈ 0.33 (3w)
- **RMSE** (root mean squared error) = typowy błąd przewidywania MMSE - nie interesuje nas to, bo nie mamy takich danych
- **„LLMs”** w papierze = DistilBERT (~66 mln parametrów) i RoBERTa (~125 mln). Modele typu transformer-enkoder fine-tunowane do klasyfikacji.

### Najważniejsze liczby
| | 2-way | 3-way |
|---|---|---|
| najlepsze **audio** (ComParE, klasyczne) | 0.70 (MLP, CTD) | 0.49 (LR, ALL) |
| najlepszy **tekst ręczny, klasyczne** | 0.76 (MLP, CTD) | 0.56 (MLP, CTD) |
| najlepszy **tekst ręczny, transformer** | **0.85** (DistilBERT CTD / ALL, RoBERTa Fluency) | **0.59** (DistilBERT, SFT) |
| najlepszy **tekst z ASR, transformer** | 0.80 (DistilBERT, ALL, Whisper) | 0.57 (RoBERTa, PFT, Whisper) |

### Wnioski
1. **tekst wygrywa z audio.** różnica ~0.15 F1 w 2-way
2. **transformery > LR/MLP**, zwłaszcza w 2-way (0.85 vs 0.76). w 3-way przewaga mała (0.59 vs 0.56)
3. **manual transcripts najlepsze**, ale automatyczna też sobie dobrze radzi
4. **3-way jest dużo trudniejsze** - dlatego weźmieny 2-way :)
5. **najlepsze zadanie:** w 2-way najlepiej wypadają CTD i SFT.
8. **brak fuzji audio + tekst** - do przetestowania u nas

---

## 5. Dla Grandly

### 5.1 Dostęp
- nie możemy commitować datasetu, ani wyciągniętych z niego cech

### 5.2 Różnice
| PROCESS-2 | Grandly |
|---|---|
| brytyjski angielski | polski |
| laptop/tablet, przeglądarka | telefon z Androidem |
| ustalone zadania (SFT/PFT/CTD) | **na razie**: dyktowanie SMS-ów (**DO DYSKUSJI**)|
| 1 sesja na osobę | wiele sesji w czasie |
| klasyfikacja między osobami | odchylenie od normy *tej* osoby |

**modelu z artykułu nie da się wziąć 1:1 :((**

### 5.3 Konkretne ćwiczenia głosowe jako osobny moduł w aplikacji
- same cechy akustyczne może być trudno przerzucić ze zbioru po angielsku na nasze dane po polsku
- analiza wiadomości głosowych może nie wystarczać - wiadomości sms raczej są krótkie i przemyślane
- zamiast analizy SMS-ów dużo lepiej by było zrobić **krótkie ćwiczenie co tydzień** (np. ekran „ĆWICZENIE PAMIĘCI”):
  - **SFT** – „wymień jak najwięcej zwierząt w minutę” - trzeba będzie zmieniać kategorie, ponieważ zadanie będzie wykonywane wiele razy
  - **PFT** – litery do ustalenia (trzeba poszukać, jakie się najlepiej sprawdzają)
  - **opis obrazka** – trzeba sprawdzić licencję Cookie Theft i do tego mieć też bazę kilku innych obrazków
- **zalety**: porównywalne nagrania w czasie, zgodność z danymi treningowymi, brak prywatnych treści, terroru i inwigilacji jak w SMS-ach
- **wady**: senior może się zestresować wykonywaniem „testu”, łatwiej uniknąć badania
- **IMO**: zalety przewyższają wady. Na określonych zadaniach będzie miliard razy łatwiej określić kognitywne zdolności seniora ORAZ zbadać trend w czasie. Wiadomości głosowe sms zawierają dużo prywatnych informacji - przechowywanie ich byłoby dosyć niebezpieczne. Ciężko byłoby przetestować model, który był wytrenowany na długich taskach, na wiadomości typu "miłego dnia, smacznej kawusi". 
- Żeby senior się nie stresował tym testem, możnaby go ukryć w module *brain health* razem z sudoku i innymi łamigłówkami. Dokłada to dużo pracy, ale byłoby ciekawe. Czat mówi, że zrobienie prostego sudoku nie jest jakoś super skomplikowane:))

### 5.4 Jakie cechy wybrać
1. **cechy z zadań fluencji:** liczba poprawnych słów, powtórzenia, wtrącenia spoza kategorii, rozkład słów w czasie, clustering (podkategorie zwierząt). Wszystko liczone z transkrypcji.
2. **cechy czasowe:** liczba i długość pauz, tempo mowy, udział ciszy
3. **akustyczne:** zestaw cech z `openSMILE` ComParE jak w papierze, albo mniejszy jak eGeMAPS. Trzeba by zrobić jakąś normalizację po płci.
4. **embeddingi audio wielojęzyczne:** model sam się uczy bez definiowana cech, trochę eksperyment

### 5.5 Przenoszenie między językami
- możemy po drodze użyć też innych zbiorów np. **ADReSS-M** (Grecki) i **ALOIS-DB** (Słowacki, podobny do Polskiego, patrz punkt 7.). 
- Możemy traktować je jako dodatkowy zbiór testowy, sprawdzający cechy akustyczne niezależne od języka.
- trenujemy na angielskim, testujemy na drugim języku -> widzimy, które cechy tracą najmniej -> te bierzemy do Grandly

### 5.6 Pipeline w aplikacji
- nagranie na telefonie przechodzi **ten sam preprocessing co w PROCESS-2**, żeby zminimalizować różnice sprzętowe
- prosić seniora, żeby ćwiczenie robił **sam** (inaczej będzie problem z odróżnieniem co mówi senior, a co osoba trzecia)
- automatyczna transkrypcja
- przechowujemy cechy i transkrypcje, nie surowe audio (albo audio krótko, do przeliczenia, potem usunąć), ponieważ po audio można kogoś rozpoznać (tego nie chcemy)
- kalibracja: pierwsze kilka pomiarów = baseline, potem score względem normy.

### 5.7 Informacje dla opiekuna
- **tylko trend / wskaźniki poszczególnych cech** – nigdy bezpośrednia diagnoza.
- pokazywać wybrane, zrozumiałe cechy: „liczba wymienionych słów w ćwiczeniu spadła z ~18 do ~12 w ostatnim miesiącu”



  
