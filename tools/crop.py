from PIL import Image
im = Image.open(r"C:\yq-build\p-access.png")
print(im.size)
crop = im.crop((0, 500, 1080, 700)).resize((1080, 200))
crop.save(r"C:\yq-build\crop-access.png")
crop2 = Image.open(r"C:\yq-build\p-settings.png").crop((0, 450, 1080, 800))
crop2.save(r"C:\yq-build\crop-settings.png")
