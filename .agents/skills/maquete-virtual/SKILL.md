---
name: maquete-virtual
description: >-
  Gera maquetes 3D navegáveis (GLB para Three.js) a partir de planta baixa de apartamento,
  pé direito e fotos reais das vistas usando Blender headless em Docker, prontas para
  landing pages de campanhas imobiliárias no BringOver CRM.
---

# Skill: Maquete Virtual 3D (Blender Headless + Three.js)

Use esta skill quando o usuário quiser criar uma **maquete virtual navegável** de um imóvel (apartamento na planta ou em construção) para usar em uma **Landing Page de campanha** do BringOver CRM.

## Pré-requisitos e Restrições do Ambiente
- **Zero instalações locais no Windows:** o Blender roda 100% headless via Docker (`nytimes/blender:4.0-cpu` ou imagem Blender Linux com `blender --background --python ...`).
- Todos os arquivos gerados para um imóvel ficam organizados em:
  `maquetes/<slug-do-imovel>/`
  - `inputs/` — planta baixa original (PNG/JPG/PDF), fotos reais das vistas (`vista-sacada.jpg`, etc.)
  - `floorplan.json` — geometria estruturada (paredes, aberturas, cômodos, câmeras/hotspots e vistas)
  - `preview-2d.svg` — prévia 2D para validação visual com o usuário antes de gerar o 3D
  - `output/<slug>.glb` — modelo 3D otimizado (< 8 MB) para a Landing Page
  - `output/cameras.json` — pontos de câmera (Dollhouse + 1ª pessoa por cômodo) para o visualizador Three.js

---

## Procedimento Passo a Passo

### Passo 1 — Coletar Insumos do Imóvel
Peça ao usuário (caso ainda não tenha enviado):
1. **Nome / slug do empreendimento** (ex.: `residencial-brisa-mar-ap402`)
2. **Planta baixa** (imagem PNG/JPG ou PDF) + **metragem privativa** ou pelo menos **1 cota de referência** (ex.: largura da sala = `3.60 m`) para calibrar a escala.
3. **Pé direito** em metros (padrão se não informado: `2.70 m`) e altura de peitoril/janela (padrão: `1.00 m` a `2.15 m`, porta-janela/sacada `0.00 m` a `2.15 m`).
4. **Fotos reais das vistas** (ex.: vista da sacada/janela tirada do andar em construção ou drone) indicando para qual fachada/parede cada foto aponta.
5. **Dados comerciais para a Landing Page** (bairro/cidade, dormitórios, vagas, metragem, campanha/UTM, WhatsApp da corretora).

### Passo 2 — Extrair Geometria para `floorplan.json`
1. Leia visualmente a planta baixa enviada e converta para `maquetes/<slug>/floorplan.json` seguindo o modelo em [floorplan.example.json](./templates/floorplan.example.json).
2. Regras de modelagem:
   - Sistema de coordenadas em **metros**, origem `(0, 0)` no canto inferior esquerdo da planta (`+X` direita, `+Y` cima).
   - Espessura padrão de paredes externas: `0.15 m`; paredes internas: `0.10 m`.
   - Toda porta (`type: "door"`) e janela/sacada (`type: "window"` / `"balcony_door"`) deve ser declarada no array `openings` da parede correspondente com `offset` (distância do início da parede), `width`, `sillHeight` e `headHeight`.
   - Defina `rooms` com polígonos/retângulos para pisos diferenciados (`wood`, `porcelain`, `balcony`, `wet`) e `hotspots` (pontos de câmera em 1ª pessoa na altura dos olhos `1.60 m` em cada cômodo principal: Sala, Sacada, Cozinha, Suíte).
   - Mapeie cada foto real da vista em `views` (posição externa a ~`4 m`–`8 m` da fachada, largura, altura e caminho da imagem).

### Passo 3 — Validação Visual 2D (Obrigatório antes do 3D)
1. Gere o preview 2D executando `render_2d_preview.py` (via Python no Docker ou local se disponível):
   ```powershell
   docker run --rm -v "${PWD}:/work" -w /work python:3.12-alpine `
     python .agents/skills/maquete-virtual/scripts/render_2d_preview.py `
     maquetes/<slug>/floorplan.json maquetes/<slug>/preview-2d.svg
   ```
2. Mostre o resumo das dimensões, cômodos e o arquivo `preview-2d.svg` ao usuário para confirmar proporções, portas e posição da sacada/vista antes de renderizar o 3D.

### Passo 4 — Gerar Maquete 3D `.glb` no Blender Headless (Docker)
Execute o script [build_maquete.py](./scripts/build_maquete.py) dentro do container Docker do Blender:
```powershell
docker run --rm -v "${PWD}:/work" -w /work nytimes/blender:4.0-cpu `
  blender --background --python .agents/skills/maquete-virtual/scripts/build_maquete.py -- `
  /work/maquetes/<slug>/floorplan.json /work/maquetes/<slug>/output/<slug>.glb
```
- O script cria automaticamente:
  - Paredes com recortes booleanos limpos de portas, janelas e guarda-corpo de vidro da sacada;
  - Pisos por cômodo com materiais PBR leves;
  - Mobiliário simplificado de referência de escala (cama, sofá, mesa, bancada) conforme `furniture`;
  - Painéis externos curvos/planos com a **foto real da vista** iluminada (emissão suave para não ficar escura dentro do ambiente);
  - Exportação `.glb` otimizada (texturas comprimidas) + `cameras.json` com coordenadas dos hotspots.
- Confira o tamanho do `.glb` gerado (meta: **< 8 MB** para abrir rápido no 4G do iPhone/Android).

### Passo 5 — Publicar na Landing Page do BringOver
1. Copie `<slug>.glb` e `cameras.json` para a pasta de assets públicos da Landing Page (`web-frontend/public/maquetes/<slug>/`).
2. Configure a rota pública `/imovel/<slug>` com:
   - Visualizador **Three.js** (Modo Maquete Dollhouse + Modo Caminhar 1ª Pessoa pelos hotspots de `cameras.json` + olhar 360° touch);
   - Formulário **Nome + WhatsApp** enviando para `POST /api/public/leads/web-form` com `campaignName`, `propertyInterestType` e `targetRegion` preenchidos automaticamente;
   - Botão pós-envio **"Falar agora no WhatsApp"** com a corretora.
3. Valide no Docker local, faça push para `main` e deploy na OCI (`https://bringover.duckdns.org/imovel/<slug>`).
