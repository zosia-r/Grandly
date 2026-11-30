import io
from pathlib import Path

import pytest
from PIL import Image

from app.services import photo_service
from app.services.blob_storage import StorageUnavailable
from app.services.photo_storage import LocalPhotoStorage

SENIORS = "/api/v1/seniors"
CAREGIVERS = "/api/v1/caregivers"


def image_file(fmt: str = "PNG", size: tuple[int, int] = (300, 200), color: str = "red", **save_args) -> bytes:
    out = io.BytesIO()
    Image.new("RGB", size, color).save(out, fmt, **save_args)
    return out.getvalue()


def upload(content: bytes, filename: str = "photo.png") -> dict:
    return {"file": (filename, content, "application/octet-stream")}


def stored_photo(storage: Path, kind: str, owner_id: str) -> Image.Image:
    return Image.open(storage / kind / f"{owner_id}.webp")


def is_red(pixel) -> bool:
    red, green, blue = pixel[:3]
    return red > 180 and green < 80 and blue < 80


def is_blue(pixel) -> bool:
    red, green, blue = pixel[:3]
    return blue > 180 and red < 80 and green < 80


@pytest.fixture
async def caregiver(make_caregiver, sign_in) -> dict:
    """The caregiver the requests are sent as."""
    user = sign_in()
    return await make_caregiver(firebase_uid=user.uid)


@pytest.fixture
async def senior(make_senior, caregiver) -> dict:
    return await make_senior(caregiver_id=caregiver["id"])


async def test_set_senior_photo_stores_a_square_webp(client, photo_storage, senior):
    response = await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file()))

    assert response.status_code == 200, response.text
    assert response.json()["photo_updated_at"] is not None
    photo = stored_photo(photo_storage, "seniors", senior["id"])
    assert (photo.format, photo.size) == ("WEBP", (256, 256))


async def test_set_photo_turns_it_upright_and_drops_the_metadata(client, photo_storage, senior):
    # Stored lying on its side: red on the left; the phone says to rotate it 90 degrees clockwise
    original = Image.new("RGB", (400, 200), "blue")
    original.paste("red", (0, 0, 200, 200))
    exif = Image.Exif()
    exif[0x0112] = 6  # Orientation
    exif[0x010F] = "PhoneMaker"  # Make
    out = io.BytesIO()
    original.save(out, "JPEG", exif=exif)

    response = await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(out.getvalue(), "photo.jpg"))

    assert response.status_code == 200, response.text
    photo = stored_photo(photo_storage, "seniors", senior["id"]).convert("RGB")
    assert is_red(photo.getpixel((128, 30)))
    assert is_blue(photo.getpixel((128, 225)))
    assert "exif" not in photo.info
    assert dict(photo.getexif()) == {}


async def test_set_photo_keeps_transparency(client, photo_storage, senior):
    out = io.BytesIO()
    Image.new("RGBA", (100, 100), (255, 0, 0, 0)).save(out, "PNG")

    await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(out.getvalue()))

    assert stored_photo(photo_storage, "seniors", senior["id"]).getpixel((128, 128))[3] == 0


@pytest.mark.parametrize(
    "content",
    [b"not an image", image_file("GIF"), image_file("BMP"), image_file()[:100]],
    ids=["text", "gif", "bmp", "truncated png"],
)
async def test_set_photo_of_another_format_returns_422(client, db, photo_storage, senior, content):
    response = await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(content))

    assert response.status_code == 422
    assert response.json() == {"detail": "The photo must be a JPEG, PNG or WebP image"}
    assert not photo_storage.exists()
    assert (await client.get(f"{SENIORS}/{senior['id']}")).json()["photo_updated_at"] is None


async def test_set_photo_too_large_returns_422(client, monkeypatch, photo_storage, senior):
    monkeypatch.setattr(photo_service, "MAX_PHOTO_BYTES", 1024 * 1024)

    response = await client.put(
        f"{SENIORS}/{senior['id']}/photo", files=upload(b"\x00" * (1024 * 1024 + 1))
    )

    assert response.status_code == 422
    assert response.json() == {"detail": "The photo can be at most 1 MB"}
    assert not photo_storage.exists()


async def test_set_photo_with_too_many_pixels_returns_422(client, monkeypatch, photo_storage, senior):
    # The check comes before decoding, so a small file declaring a huge image is never decoded
    monkeypatch.setattr(photo_service, "MAX_PHOTO_PIXELS", 2_000_000)

    response = await client.put(
        f"{SENIORS}/{senior['id']}/photo", files=upload(image_file(size=(2000, 1001)))
    )

    assert response.status_code == 422
    assert response.json() == {"detail": "The photo can have at most 2 megapixels"}
    assert not photo_storage.exists()


async def test_set_photo_again_replaces_it(client, photo_storage, senior):
    first = await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file(color="red")))

    second = await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file(color="blue")))

    assert second.json()["photo_updated_at"] > first.json()["photo_updated_at"]
    photo = stored_photo(photo_storage, "seniors", senior["id"]).convert("RGB")
    assert is_blue(photo.getpixel((128, 128)))
    assert [path.name for path in (photo_storage / "seniors").iterdir()] == [f"{senior['id']}.webp"]


async def test_set_photo_returns_503_when_the_storage_is_down(client, monkeypatch, senior):
    async def storage_down(self, path, data):
        raise StorageUnavailable

    monkeypatch.setattr(LocalPhotoStorage, "save", storage_down)

    response = await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file()))

    assert response.status_code == 503
    assert (await client.get(f"{SENIORS}/{senior['id']}")).json()["photo_updated_at"] is None


async def test_get_senior_photo(client, senior):
    await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file()))

    response = await client.get(f"{SENIORS}/{senior['id']}/photo")

    assert response.status_code == 200
    assert response.headers["Content-Type"] == "image/webp"
    assert response.headers["Cache-Control"] == "private, no-cache"
    assert Image.open(io.BytesIO(response.content)).size == (256, 256)


async def test_get_senior_photo_with_current_etag_returns_304(client, senior):
    await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file()))
    etag = (await client.get(f"{SENIORS}/{senior['id']}/photo")).headers["ETag"]

    response = await client.get(f"{SENIORS}/{senior['id']}/photo", headers={"If-None-Match": etag})

    assert response.status_code == 304
    assert response.headers["ETag"] == etag
    assert response.content == b""


async def test_get_senior_photo_after_a_change_returns_the_new_one(client, senior):
    await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file(color="red")))
    old_etag = (await client.get(f"{SENIORS}/{senior['id']}/photo")).headers["ETag"]
    await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file(color="blue")))

    response = await client.get(f"{SENIORS}/{senior['id']}/photo", headers={"If-None-Match": old_etag})

    assert response.status_code == 200
    assert response.headers["ETag"] != old_etag


async def test_get_senior_photo_without_one_returns_404(client, senior):
    response = await client.get(f"{SENIORS}/{senior['id']}/photo")

    assert response.status_code == 404
    assert response.json() == {"detail": "Photo not found"}


async def test_senior_phone_can_see_but_not_set_its_photo(client, senior, sign_in_senior):
    await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file()))
    sign_in_senior(senior["id"])

    assert (await client.get(f"{SENIORS}/{senior['id']}/photo")).status_code == 200
    assert (await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file()))).status_code == 403
    assert (await client.delete(f"{SENIORS}/{senior['id']}/photo")).status_code == 403


async def test_photo_of_someone_elses_senior_returns_404(client, photo_storage, make_senior, senior):
    other = await make_senior()

    assert (await client.put(f"{SENIORS}/{other['id']}/photo", files=upload(image_file()))).status_code == 404
    assert (await client.get(f"{SENIORS}/{other['id']}/photo")).status_code == 404
    assert (await client.delete(f"{SENIORS}/{other['id']}/photo")).status_code == 404
    assert not photo_storage.exists()


async def test_standalone_senior_cannot_see_photos(client, senior, sign_in_anonymous):
    await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file()))
    sign_in_anonymous()

    response = await client.get(f"{SENIORS}/{senior['id']}/photo")

    assert response.status_code == 403


async def test_delete_senior_photo(client, photo_storage, senior):
    await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file()))

    response = await client.delete(f"{SENIORS}/{senior['id']}/photo")

    assert response.status_code == 204
    assert not (photo_storage / "seniors" / f"{senior['id']}.webp").exists()
    assert (await client.get(f"{SENIORS}/{senior['id']}")).json()["photo_updated_at"] is None
    assert (await client.get(f"{SENIORS}/{senior['id']}/photo")).status_code == 404


async def test_delete_senior_photo_without_one_returns_204(client, senior):
    response = await client.delete(f"{SENIORS}/{senior['id']}/photo")

    assert response.status_code == 204


async def test_delete_senior_removes_the_photo(client, photo_storage, make_senior, caregiver, senior):
    other = await make_senior(caregiver_id=caregiver["id"])
    await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file()))
    await client.put(f"{SENIORS}/{other['id']}/photo", files=upload(image_file()))

    response = await client.delete(f"{SENIORS}/{senior['id']}")

    assert response.status_code == 204
    assert [path.name for path in (photo_storage / "seniors").iterdir()] == [f"{other['id']}.webp"]


async def test_set_caregiver_photo(client, photo_storage, caregiver):
    response = await client.put(f"{CAREGIVERS}/{caregiver['id']}/photo", files=upload(image_file()))

    assert response.status_code == 200, response.text
    assert response.json()["photo_updated_at"] is not None
    assert stored_photo(photo_storage, "caregivers", caregiver["id"]).size == (256, 256)
    assert (await client.get(f"{CAREGIVERS}/{caregiver['id']}/photo")).status_code == 200


async def test_delete_caregiver_photo(client, photo_storage, caregiver):
    await client.put(f"{CAREGIVERS}/{caregiver['id']}/photo", files=upload(image_file()))

    response = await client.delete(f"{CAREGIVERS}/{caregiver['id']}/photo")

    assert response.status_code == 204
    assert not (photo_storage / "caregivers" / f"{caregiver['id']}.webp").exists()
    assert (await client.get(f"{CAREGIVERS}/{caregiver['id']}")).json()["photo_updated_at"] is None


async def test_photo_of_another_caregiver_returns_404(client, photo_storage, make_caregiver, caregiver):
    other = await make_caregiver()

    assert (await client.put(f"{CAREGIVERS}/{other['id']}/photo", files=upload(image_file()))).status_code == 404
    assert (await client.get(f"{CAREGIVERS}/{other['id']}/photo")).status_code == 404
    assert (await client.delete(f"{CAREGIVERS}/{other['id']}/photo")).status_code == 404
    assert not photo_storage.exists()


async def test_senior_phone_sees_its_caregivers_photo(client, caregiver, senior, sign_in_senior):
    await client.put(f"{CAREGIVERS}/{caregiver['id']}/photo", files=upload(image_file()))
    sign_in_senior(senior["id"])

    senior_data = (await client.get(f"{SENIORS}/{senior['id']}")).json()
    response = await client.get(f"{CAREGIVERS}/{caregiver['id']}/photo")

    assert senior_data["caregiver_photo_updated_at"] is not None
    assert response.status_code == 200
    assert response.headers["Content-Type"] == "image/webp"


async def test_senior_phone_cannot_see_another_caregivers_photo(
    client, make_caregiver, as_caregiver, senior, sign_in_senior
):
    other = await make_caregiver()
    async with as_caregiver(other["id"]):
        await client.put(f"{CAREGIVERS}/{other['id']}/photo", files=upload(image_file()))
    sign_in_senior(senior["id"])

    response = await client.get(f"{CAREGIVERS}/{other['id']}/photo")

    assert response.status_code == 404


async def test_delete_caregiver_removes_their_photos_and_their_seniors(
    client, photo_storage, make_senior, as_caregiver, caregiver, senior
):
    other = await make_senior()
    await client.put(f"{CAREGIVERS}/{caregiver['id']}/photo", files=upload(image_file()))
    await client.put(f"{SENIORS}/{senior['id']}/photo", files=upload(image_file()))
    async with as_caregiver(other["caregiver_id"]):
        await client.put(f"{SENIORS}/{other['id']}/photo", files=upload(image_file()))

    response = await client.delete(f"{CAREGIVERS}/{caregiver['id']}")

    assert response.status_code == 204
    assert list((photo_storage / "caregivers").iterdir()) == []
    assert [path.name for path in (photo_storage / "seniors").iterdir()] == [f"{other['id']}.webp"]
