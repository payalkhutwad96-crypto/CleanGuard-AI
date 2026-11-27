from pathlib import Path
import shutil

BASE = Path(r"C:\Users\user\Desktop\CleanGuardAI-YOLO")

SOURCE = BASE / "vegetable_dataset"
DEST = BASE / "final_dataset"

# Food dataset class mapping:
# Old class 31 -> Final class 6 = VEGETABLE_WASTE
# Old class 19 -> Final class 7 = OTHER_WASTE
CLASS_MAP = {
    31: 6,
    19: 7
}

IMAGE_EXTENSIONS = [
    ".jpg",
    ".jpeg",
    ".png",
    ".JPG",
    ".JPEG",
    ".PNG"
]


def find_image(images_dir, stem):
    """Find the image matching a YOLO label filename."""
    for ext in IMAGE_EXTENSIONS:
        image_path = images_dir / f"{stem}{ext}"

        if image_path.exists():
            return image_path

    return None


def process_split(split):
    source_images = SOURCE / split / "images"
    source_labels = SOURCE / split / "labels"

    dest_images = DEST / split / "images"
    dest_labels = DEST / split / "labels"

    # Create destination folders automatically
    dest_images.mkdir(parents=True, exist_ok=True)
    dest_labels.mkdir(parents=True, exist_ok=True)

    # Check source folders
    if not source_images.exists():
        print(f"\nWARNING: Images folder not found: {source_images}")
        return

    if not source_labels.exists():
        print(f"\nWARNING: Labels folder not found: {source_labels}")
        return

    copied = 0
    skipped = 0
    missing_images = 0
    vegetable_count = 0
    other_waste_count = 0

    # Process every label file
    for label_file in source_labels.glob("*.txt"):

        new_lines = []

        try:
            lines = label_file.read_text(
                encoding="utf-8"
            ).splitlines()

        except UnicodeDecodeError:
            lines = label_file.read_text(
                encoding="latin-1"
            ).splitlines()

        for line in lines:
            parts = line.strip().split()

            # Valid YOLO detection label requires:
            # class x_center y_center width height
            if len(parts) < 5:
                continue

            try:
                old_class = int(parts[0])

            except ValueError:
                continue

            # Keep only Vegetable and Other Waste
            if old_class not in CLASS_MAP:
                continue

            new_class = CLASS_MAP[old_class]

            # Replace old class ID with CleanGuard class ID
            new_line = " ".join(
                [str(new_class)] + parts[1:]
            )

            new_lines.append(new_line)

            if new_class == 6:
                vegetable_count += 1

            elif new_class == 7:
                other_waste_count += 1

        # Skip labels/images that do not contain our required classes
        if not new_lines:
            skipped += 1
            continue

        # Find matching image
        image_file = find_image(
            source_images,
            label_file.stem
        )

        if image_file is None:
            print(
                f"IMAGE NOT FOUND: {label_file.name}"
            )
            missing_images += 1
            continue

        # Prefix prevents filename collisions
        new_stem = f"food_{label_file.stem}"

        destination_image = (
            dest_images
            / f"{new_stem}{image_file.suffix}"
        )

        destination_label = (
            dest_labels
            / f"{new_stem}.txt"
        )

        # Copy image
        shutil.copy2(
            image_file,
            destination_image
        )

        # Save remapped YOLO labels
        destination_label.write_text(
            "\n".join(new_lines) + "\n",
            encoding="utf-8"
        )

        copied += 1

    print("\n" + "=" * 45)
    print(f"{split.upper()} COMPLETE")
    print("=" * 45)
    print(f"Images copied: {copied}")
    print(f"Skipped labels: {skipped}")
    print(f"Missing images: {missing_images}")
    print(
        f"VEGETABLE_WASTE annotations: "
        f"{vegetable_count}"
    )
    print(
        f"OTHER_WASTE annotations: "
        f"{other_waste_count}"
    )


# Process all dataset splits
for split in ["train", "valid", "test"]:
    process_split(split)


print("\n" + "=" * 45)
print("MERGE COMPLETED SUCCESSFULLY")
print("Final dataset location:")
print(DEST)
print("=" * 45)