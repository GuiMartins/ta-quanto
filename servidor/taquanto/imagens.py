"""Transforma PDF ou imagem em páginas JPEG prontas para a IA."""

import io

import pypdfium2 as pdfium
from PIL import Image, ImageOps, UnidentifiedImageError

from .modelos import ErroColeta

LADO_MAXIMO = 2200
PAGINAS_MAXIMAS = 40
Image.MAX_IMAGE_PIXELS = 80_000_000


def _jpeg(imagem: Image.Image) -> bytes:
    imagem = ImageOps.exif_transpose(imagem).convert("RGB")
    imagem.thumbnail((LADO_MAXIMO, LADO_MAXIMO), Image.Resampling.LANCZOS)
    saida = io.BytesIO()
    imagem.save(saida, "JPEG", quality=88)
    return saida.getvalue()


def paginas(conteudo: bytes) -> list[bytes]:
    if conteudo[:1024].lstrip().startswith(b"%PDF"):
        return _paginas_pdf(conteudo)
    try:
        with Image.open(io.BytesIO(conteudo)) as imagem:
            return [_jpeg(imagem)]
    except (UnidentifiedImageError, OSError, Image.DecompressionBombError) as erro:
        raise ErroColeta("O arquivo não é uma imagem nem um PDF que dê para abrir.") from erro


def _paginas_pdf(conteudo: bytes) -> list[bytes]:
    try:
        documento = pdfium.PdfDocument(conteudo)
    except pdfium.PdfiumError as erro:
        raise ErroColeta("Não consegui abrir o PDF do encarte.") from erro
    try:
        saida = []
        for i in range(min(len(documento), PAGINAS_MAXIMAS)):
            pagina = documento[i]
            escala = LADO_MAXIMO / max(pagina.get_width(), pagina.get_height(), 1)
            saida.append(_jpeg(pagina.render(scale=min(escala, 6)).to_pil()))
            pagina.close()
        return saida
    finally:
        documento.close()
