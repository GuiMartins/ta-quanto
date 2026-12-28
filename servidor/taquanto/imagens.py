"""Transforma PDF ou imagem em páginas JPEG prontas para a IA."""

import io

import pypdfium2 as pdfium
from PIL import Image, ImageOps, UnidentifiedImageError

from .modelos import ErroColeta

LADO_PAGINA = 4400  # guarda o detalhe do original para poder cortar
LADO_MAXIMO = 2200  # o que vai para a IA em cada imagem
SOBRA = 0.13  # a emenda repete 26% da página, para nenhuma oferta ficar cortada nas duas metades
PAGINAS_MAXIMAS = 40
Image.MAX_IMAGE_PIXELS = 80_000_000


def _jpeg(imagem: Image.Image, lado: int, qualidade: int = 88) -> bytes:
    imagem = ImageOps.exif_transpose(imagem).convert("RGB")
    imagem.thumbnail((lado, lado), Image.Resampling.LANCZOS)
    saida = io.BytesIO()
    imagem.save(saida, "JPEG", quality=qualidade)
    return saida.getvalue()


def reduzida(pagina: bytes) -> bytes:
    with Image.open(io.BytesIO(pagina)) as imagem:
        return _jpeg(imagem, LADO_MAXIMO)


def metades(pagina: bytes) -> list[bytes]:
    """Corta o lado maior em dois. Em página cheia, a IA erra menos preços assim."""
    with Image.open(io.BytesIO(pagina)) as imagem:
        largura, altura = imagem.size
        if altura >= largura:
            corte = round(altura * (0.5 + SOBRA)), round(altura * (0.5 - SOBRA))
            caixas = (0, 0, largura, corte[0]), (0, corte[1], largura, altura)
        else:
            corte = round(largura * (0.5 + SOBRA)), round(largura * (0.5 - SOBRA))
            caixas = (0, 0, corte[0], altura), (corte[1], 0, largura, altura)
        return [_jpeg(imagem.crop(caixa), LADO_MAXIMO) for caixa in caixas]


def paginas(conteudo: bytes) -> list[bytes]:
    if conteudo[:1024].lstrip().startswith(b"%PDF"):
        return _paginas_pdf(conteudo)
    try:
        with Image.open(io.BytesIO(conteudo)) as imagem:
            return [_jpeg(imagem, LADO_PAGINA, 92)]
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
            escala = LADO_PAGINA / max(pagina.get_width(), pagina.get_height(), 1)
            saida.append(_jpeg(pagina.render(scale=min(escala, 6)).to_pil(), LADO_PAGINA, 92))
            pagina.close()
        return saida
    finally:
        documento.close()
