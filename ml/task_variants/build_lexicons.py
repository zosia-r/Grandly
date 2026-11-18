"""Builds the SFT lexicons (params.lexicon in voice.task_variants), see reports/cognitive_tasks.md §6.

Each lexicon = Polish lemmas of the category's WordNet synsets and all their hyponyms
(Open Multilingual Wordnet 2.0, Polish data from plWordNet, read through NLTK as in 04_features)
+ EXTRA (common words missing in the wordnet) - EXCLUDE (category names and wrong hits).
Cities come from Wikidata snapshots in sources/ instead of the wordnet.

Output: sft_lexicons.json {category_code: [lemma, ...]}, lower case, Polish characters kept,
multi-word lemmas with spaces. Run once; the result is copied into the seed migration.

    python build_lexicons.py

Wikidata snapshots (SPARQL, labels in Polish, downloaded 2026-11-17):
- wikidata_cities_pl.csv:   ?c wdt:P31/wdt:P279* wd:Q515 ; wdt:P17 wd:Q36   (cities in Poland)
- wikidata_capitals.csv:    ?country wdt:P31 wd:Q6256 ; wdt:P36 ?c         (capitals of countries)
- wikidata_big_cities.csv:  ?c wdt:P31 wd:Q1549591                          (cities > 100 000)
"""

import csv
import json
from pathlib import Path

import nltk
from nltk.corpus import wordnet as wn

HERE = Path(__file__).parent
SOURCES = HERE / "sources"

ROOTS = {
    "ANIMALS": ["animal.n.01"],
    "BODY_PARTS": ["body_part.n.01"],
    "CLOTHES": ["clothing.n.01", "footwear.n.02", "headdress.n.01", "handwear.n.01"],
    "SUPERMARKET": ["food.n.01", "food.n.02", "beverage.n.01", "toiletry.n.01", "cleansing_agent.n.01",
                    "tissue.n.02", "battery.n.02", "light_bulb.n.01"],
}

EXTRA = {
    "ANIMALS": ["szczupak", "sum", "pstrąg", "dorsz", "śledź", "łosoś", "okoń", "leszcz", "płotka",
                "kurczak", "prosię", "jagnię", "źrebię", "cielę", "kocię", "szczeniak", "pisklę"],
    "BODY_PARTS": ["stopa", "włos", "włosy", "palec", "pępek", "płuco", "ręka", "kark", "łydka", "udo",
                   "pośladek", "skroń", "powieka", "rzęsa", "brew", "warga", "dziąsło", "podbródek",
                   "nadgarstek", "kostka", "żebro", "kręgosłup", "nerka", "mózg", "jelito", "pęcherz"],
    "CLOTHES": ["sukienka", "szalik", "garnitur", "marynarka", "kamizelka", "kozak", "rajstopy", "podkolanówki",
                "bluza", "polar", "kurtka", "płaszcz", "kombinezon", "fartuch", "szlafrok", "kapcie",
                "pantofle", "klapki", "trampki", "adidasy", "półbuty", "kozaki", "beret", "chustka",
                "golf", "podkoszulek", "koszulka", "stanik", "slipy", "bokserki", "leginsy", "dżinsy"],
    "SUPERMARKET": ["kiełbasa", "parówka", "sok", "cukierek", "proszek do prania", "płyn do naczyń",
                    "papier toaletowy", "ręcznik papierowy", "chusteczki", "pasta do zębów", "szczoteczka do zębów",
                    "gąbka", "worki na śmieci", "folia aluminiowa", "zapałki", "świeczka", "gazeta", "bateria",
                    "żarówka", "pieluchy", "karma dla kota", "karma dla psa", "kwiaty", "chipsy", "paluszki",
                    "płatki śniadaniowe", "musztarda", "ketchup", "majonez", "jogurt", "kefir", "śmietana",
                    "twaróg", "parówki", "wędlina", "pasztet", "konserwa", "drożdże", "przyprawy", "olej"],
    "CITIES": [],
}

# category names and their main subcategories are not exemplars (Gliwa 2019), plus wrong hits
EXCLUDE = {
    "ANIMALS": ["zwierzę", "zwierzęta", "ssak", "ptak", "gad", "płaz", "ryba", "owad", "stworzenie", "bestia",
                "zwierzę domowe", "zwierzę gospodarskie", "drób", "bydło", "trzoda", "dziczyzna", "zwierzyna"],
    "BODY_PARTS": ["część ciała", "ciało", "narząd", "organ", "tkanka"],
    "CLOTHES": ["ubranie", "odzież", "strój", "ubiór", "garderoba", "obuwie", "nakrycie głowy",
                "element garderoby", "dodatek", "wyprawa", "wyprawka", "przebranie", "prezerwatywa"],
    "SUPERMARKET": ["jedzenie", "żywność", "pokarm", "napój", "produkt", "artykuł spożywczy", "kosmetyk",
                    "środek czystości", "wegetarianizm", "lunch", "obiad", "śniadanie", "kolacja", "posiłek",
                    "danie", "dieta"],
    "CITIES": ["miasto", "stolica", "metropolia"],
}

# typical answers that must be in the lexicon (smoke test, not exhaustive)
MUST_HAVE = {
    "ANIMALS": "kot pies krowa koń kura świnia owca koza kaczka gęś indyk królik mysz lew tygrys słoń żyrafa "
               "małpa niedźwiedź wilk lis zając sarna jeleń dzik wiewiórka jeż żaba wąż karp szczupak wróbel "
               "bocian sowa orzeł kogut byk",
    "BODY_PARTS": "głowa ręka noga oko ucho nos usta ząb język szyja ramię łokieć dłoń palec kolano stopa pięta "
                  "brzuch plecy serce płuco wątroba żołądek włos czoło broda policzek paznokieć biodro pępek",
    "CLOTHES": "spodnie koszula sukienka spódnica sweter kurtka płaszcz czapka szalik rękawiczka skarpetka but "
               "bluzka marynarka krawat majtki biustonosz piżama kapelusz kamizelka garnitur dres rajstopy sandał",
    "SUPERMARKET": "chleb mleko masło ser jajko jogurt mięso kiełbasa szynka ryba jabłko banan pomidor ziemniak "
                   "cebula marchew cukier mąka sól makaron ryż kawa herbata woda sok piwo wino czekolada cukierek "
                   "mydło szampon",
    "CITIES": "warszawa kraków łódź wrocław poznań gdańsk szczecin lublin katowice białystok paryż londyn rzym "
              "berlin madryt wiedeń praga moskwa lwów wilno",
}


def norm(lemma: str) -> str:
    return lemma.replace("_", " ").strip().lower()


def wordnet_lemmas(roots: list[str]) -> set[str]:
    out = set()
    for root in roots:
        top = wn.synset(root)
        for s in {top} | set(top.closure(lambda x: x.hyponyms() + x.instance_hyponyms())):
            for lemma in s.lemma_names("pol"):
                # capitalised lemmas outside CITIES are Latin taxon names (Bramidae) or proper names
                if lemma[:1].isupper():
                    continue
                out.add(norm(lemma))
    return out


def wikidata_lemmas(*files: str) -> set[str]:
    out = set()
    for name in files:
        with open(SOURCES / name, encoding="utf-8") as f:
            out |= {norm(row["l"]) for row in csv.DictReader(f)}
    return out


def city_lemmas() -> set[str]:
    from_wordnet = set()
    top = wn.synset("city.n.01")
    for s in top.closure(lambda x: x.hyponyms() + x.instance_hyponyms()):
        from_wordnet |= {norm(l) for l in s.lemma_names("pol")}
    return from_wordnet | wikidata_lemmas("wikidata_cities_pl.csv", "wikidata_capitals.csv", "wikidata_big_cities.csv")


def main() -> None:
    nltk.download("wordnet", quiet=True)
    nltk.download("omw-2.0", quiet=True)

    lexicons = {}
    for code in ["ANIMALS", "CITIES", "BODY_PARTS", "CLOTHES", "SUPERMARKET"]:
        base = city_lemmas() if code == "CITIES" else wordnet_lemmas(ROOTS[code])
        lexicon = (base | {norm(w) for w in EXTRA[code]}) - {norm(w) for w in EXCLUDE[code]}
        # one-letter and empty entries are noise
        lexicon = sorted(w for w in lexicon if len(w) > 1)
        missing = [w for w in MUST_HAVE[code].split() if w not in lexicon]
        print(f"{code:12s} wordnet/wikidata {len(base):5d} | lexicon {len(lexicon):5d} | missing typical: {missing}")
        lexicons[code] = lexicon

    out = HERE / "sft_lexicons.json"
    out.write_text(json.dumps(lexicons, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print("saved", out)


if __name__ == "__main__":
    main()
