from dataclasses import dataclass

from app.schemas.image import ImageCategory, ImageGenerationRequest, ImageLanguage


@dataclass(frozen=True)
class Scene:
    occasion: str
    character: str | None
    # Accusative, follows "Na obrazku widać"
    details: str | None
    mood: str
    captions: dict[ImageLanguage, str]


SCENES: dict[ImageCategory, Scene] = {
    ImageCategory.MORNING: Scene(
        occasion="z życzeniami na dzień dobry",
        character="rudy kot",
        details="okno w porannym słońcu, filiżankę parującej kawy i kwiaty na parapecie",
        mood="spokojny i radosny",
        captions={ImageLanguage.PL: "Miłego poranka!", ImageLanguage.EN: "Good morning!"},
    ),
    ImageCategory.EVENING: Scene(
        occasion="z życzeniami na dobranoc",
        character="mały miś",
        details="przytulny pokój wieczorem, księżyc i gwiazdy za oknem oraz ciepłe światło lampki",
        mood="spokojny i kojący",
        captions={ImageLanguage.PL: "Dobrej nocy!", ImageLanguage.EN: "Good night!"},
    ),
    ImageCategory.BIRTHDAY: Scene(
        occasion="z życzeniami urodzinowymi",
        character="wesoły piesek",
        details="tort ze świeczkami, kolorowe balony i prezenty",
        mood="radosny i świąteczny",
        captions={ImageLanguage.PL: "Wszystkiego najlepszego!", ImageLanguage.EN: "Happy birthday!"},
    ),
    ImageCategory.NAME_DAY: Scene(
        occasion="z życzeniami imieninowymi",
        character="uśmiechnięty jeżyk",
        details="duży bukiet kwiatów, prezent z kokardą i filiżankę herbaty",
        mood="radosny i serdeczny",
        captions={ImageLanguage.PL: "Sto lat w dniu imienin!", ImageLanguage.EN: "Happy name day!"},
    ),
    ImageCategory.CHRISTMAS: Scene(
        occasion="z życzeniami bożonarodzeniowymi",
        character="mały bałwanek",
        details="ubraną choinkę z lampkami, prezenty pod choinką i śnieg za oknem",
        mood="ciepły i rodzinny",
        captions={ImageLanguage.PL: "Wesołych Świąt!", ImageLanguage.EN: "Merry Christmas!"},
    ),
    ImageCategory.EASTER: Scene(
        occasion="z życzeniami wielkanocnymi",
        character="puszysty zajączek",
        details="koszyczek z kolorowymi pisankami, wiosenne kwiaty i bazie",
        mood="wiosenny i radosny",
        captions={ImageLanguage.PL: "Wesołych Świąt Wielkanocnych!", ImageLanguage.EN: "Happy Easter!"},
    ),
    ImageCategory.WELL_WISHES: Scene(
        occasion="z serdecznymi życzeniami",
        character="mały ptaszek",
        details="kwitnący ogród w słońcu i kolorowe motyle",
        mood="pogodny i serdeczny",
        captions={ImageLanguage.PL: "Wszystkiego dobrego!", ImageLanguage.EN: "All the best!"},
    ),
    ImageCategory.THANKS: Scene(
        occasion="z podziękowaniami",
        character="uroczy miś",
        details="bukiet kwiatów i małe serduszka",
        mood="wdzięczny i ciepły",
        captions={ImageLanguage.PL: "Dziękuję!", ImageLanguage.EN: "Thank you!"},
    ),
    ImageCategory.OTHER: Scene(
        occasion="z życzeniami",
        character=None,
        details=None,
        mood="ciepły i radosny",
        captions={ImageLanguage.PL: "Serdeczne pozdrowienia!", ImageLanguage.EN: "Warm wishes!"},
    ),
}


def build_prompt(request: ImageGenerationRequest) -> str:
    # Never say "pocztówka" (postcard): the model then draws a frame
    scene = SCENES[request.category]
    character = request.character or scene.character
    caption = request.text or scene.captions[request.language]

    sentences = [
        f"Ciepła, przyjazna ilustracja {scene.occasion}, narysowana miękką akwarelą w pastelowych kolorach."
    ]
    if character:
        sentences.append(f"Głównym bohaterem obrazka jest {character}.")
    if scene.details:
        sentences.append(f"Na obrazku widać {scene.details}.")
    if request.notes:
        prefix = "Na obrazku" if request.category == ImageCategory.OTHER else "Dodatkowo na obrazku"
        sentences.append(f"{prefix}: {request.notes.rstrip('.')}.")
    sentences += [
        f"Nastrój jest {scene.mood}.",
        f'Na górze obrazka widnieje czytelny, ozdobny napis: "{caption}", '
        "zapisany dokładnie w tym brzmieniu; poza nim na obrazku nie ma żadnych innych napisów.",
        "Obrazek jest pełnoekranowy, w formacie pionowym, bez ramki.",
    ]
    return " ".join(sentences)
