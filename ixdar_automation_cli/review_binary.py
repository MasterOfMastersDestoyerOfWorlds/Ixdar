"""Binary DSLNOTES v2. All numeric fields use big-endian byte order."""

from io import BytesIO
import struct

HEADER = b"DSLNOTES\x00\x00\x00\x02"
VECTORS = ("position", "target", "up", "orbitTarget")
LENS = ("azimuth", "elevation", "distance", "roll", "fov")


class Reader(BytesIO):
    def take(self, size):
        if size < 0 or size > self.getbuffer().nbytes - self.tell():
            raise ValueError("Invalid review length")
        return self.read(size)

    def unpack(self, fmt):
        layout = struct.Struct(">" + fmt)
        return layout.unpack(self.take(layout.size))

    def count(self):
        (size,) = self.unpack("i")
        if size < 0 or size > self.getbuffer().nbytes - self.tell():
            raise ValueError("Invalid review length")
        return size

    def text(self):
        return self.take(self.count()).decode("utf-8")

    def camera(self):
        if not self.unpack("?")[0]:
            return None
        result = {key: self.unpack("3f") for key in VECTORS}
        result.update(zip(LENS, self.unpack("5f")))
        (result["orthographic"],) = self.unpack("?")
        return result

    def note(self):
        note = dict(id=self.text(), text=self.text(), status=self.text())
        if note["status"] not in ("OPEN", "REVIEW", "DONE"):
            raise ValueError("Unknown review status")
        anchor = dict(
            revision=self.text(), capture=self.text() or None, camera=self.camera()
        )
        anchor["x"], anchor["y"], anchor["face"] = self.unpack("3i")
        if self.unpack("?")[0]:
            anchor["triangle"] = self.unpack("3i")
            anchor["barycentric"] = self.unpack("3f")
            anchor["position"] = self.unpack("3f")
        anchor["tags"] = [self.text() for _ in range(self.count())]
        note["attachments"] = [self.text() for _ in range(self.count())]
        anchor["lines"] = [self.unpack("i")[0] for _ in range(self.count())]
        note["anchor"] = anchor
        for key in ("history", "replies"):
            note[key] = [
                dict(time=self.text(), text=self.text()) for _ in range(self.count())
            ]
        return note

    def book(self):
        if self.take(len(HEADER)) != HEADER:
            raise ValueError("Unsupported .dslnotes format")
        sources = {}
        for _ in range(self.count()):
            revision = self.text()
            if revision in sources:
                raise ValueError("Duplicate source revision")
            sources[revision] = self.text()
        captures = []
        images = set()
        for _ in range(self.count()):
            image, revision = self.text(), self.text()
            if image in images or revision not in sources:
                raise ValueError("Invalid capture")
            images.add(image)
            camera = self.camera()
            strokes = []
            for _ in range(self.count()):
                (hue,) = self.unpack("f")
                points = [self.unpack("2f") for _ in range(self.count())]
                strokes.append(dict(hue=hue, points=points))
            captures.append(
                dict(image=image, revision=revision, camera=camera, strokes=strokes)
            )
        notes = [self.note() for _ in range(self.count())]
        if len({note["id"] for note in notes}) != len(notes) or any(
            n["anchor"]["revision"] not in sources for n in notes
        ):
            raise ValueError("Invalid review thread")
        if self.read(1):
            raise ValueError("Trailing review data")
        return dict(sources=sources, captures=captures, notes=notes)


class Writer(BytesIO):
    def pack(self, fmt, *args):
        self.write(struct.pack(">" + fmt, *args))

    def text(self, text):
        data = text.encode("utf-8")
        self.pack("i", len(data))
        self.write(data)

    def camera(self, camera):
        self.pack("?", camera is not None)
        if camera is not None:
            for key in VECTORS:
                self.pack("3f", *camera[key])
            self.pack("5f?", *(camera[key] for key in LENS), camera["orthographic"])

    def note(self, note):
        anchor = note["anchor"]
        for value in (
            note["id"],
            note["text"],
            note["status"],
            anchor["revision"],
            anchor.get("capture") or "",
        ):
            self.text(value)
        self.camera(anchor.get("camera"))
        picked = anchor.get("triangle") is not None
        self.pack("3i?", anchor["x"], anchor["y"], anchor["face"], picked)
        if picked:
            self.pack("3i", *anchor["triangle"])
            self.pack("3f", *anchor["barycentric"])
            self.pack("3f", *anchor["position"])
        for values in (anchor["tags"], note["attachments"]):
            self.pack("i", len(values))
            for value in values:
                self.text(value)
        self.pack("i", len(anchor["lines"]))
        for line in anchor["lines"]:
            self.pack("i", line)
        for key in ("history", "replies"):
            self.pack("i", len(note[key]))
            for entry in note[key]:
                self.text(entry["time"])
                self.text(entry["text"])

    def book(self, document):
        self.write(HEADER)
        self.pack("i", len(document["sources"]))
        for revision, source in document["sources"].items():
            self.text(revision)
            self.text(source)
        self.pack("i", len(document["captures"]))
        for capture in document["captures"]:
            self.text(capture["image"])
            self.text(capture["revision"])
            self.camera(capture.get("camera"))
            self.pack("i", len(capture["strokes"]))
            for stroke in capture["strokes"]:
                self.pack("fi", stroke["hue"], len(stroke["points"]))
                for point in stroke["points"]:
                    self.pack("2f", *point)
        self.pack("i", len(document["notes"]))
        for note in document["notes"]:
            self.note(note)
        return self.getvalue()
