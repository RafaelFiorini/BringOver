# Plano — Maquetes Virtuais 3D Navegáveis para Campanhas (BringOver CRM)

## Objetivo
Permitir que, **1 vez por mês** (ou a cada nova campanha de imóvel em construção), a equipe escolha um apartamento, envie a **planta baixa**, o **pé direito** e as **fotos reais das vistas**, e gere rapidamente uma **maquete 3D navegável** embarcada em uma **Landing Page** no BringOver CRM (`https://bringover.duckdns.org/imovel/<slug>`), com captura automática de leads direto para o funil e SLA do CRM.

---

## Arquitetura do Pipeline (100% Docker — sem instalar Blender localmente)

```text
[Planta Baixa + Pé Direito + Fotos da Vista]
                  │
                  ▼
  1. Leitura multimodal -> floorplan.json
     + preview-2d.svg (validação rápida de medidas e aberturas)
                  │
                  ▼
  2. Blender Headless via Docker (Python bpy)
     .agents/skills/maquete-virtual/scripts/build_maquete.py
     • Levanta paredes no pé direito exato
     • Recorta portas, janelas e guarda-corpo de vidro
     • Aplica pisos por cômodo e mobília base de escala
     • Projeta fotos reais das vistas fora das janelas/sacada
     • Exporta <slug>.glb (< 8 MB) + cameras.json
                  │
                  ▼
  3. Landing Page Pública no BringOver (/imovel/<slug>)
     • Visualizador Three.js responsivo (iPhone / Android / Desktop)
     • Modo Maquete 3D (Dollhouse / girar e dar zoom de cima)
     • Modo Caminhar (1ª Pessoa por cômodo via hotspots + 360° touch)
     • Formulário Nome + WhatsApp -> POST /api/public/leads/web-form
     • Botão pós-envio "Falar agora no WhatsApp" + Meta Pixel opcional
```

---

## Estrutura de Arquivos da Skill e dos Imóveis

```text
BringOver/
├── .agents/skills/maquete-virtual/
│   ├── SKILL.md                           # Instruções da skill (descoberta automática pelo agente)
│   ├── scripts/
│   │   ├── render_2d_preview.py           # Gera preview-2d.svg para validação rápida
│   │   └── build_maquete.py               # Script Blender headless (bpy) -> .glb + cameras.json
│   └── templates/
│       └── floorplan.example.json         # Modelo de planta estruturada
├── docs/
│   └── maquete-virtual-plan.md            # Este documento
└── maquetes/                              # (Criada por campanha/imóvel)
    └── <slug-do-imovel>/
        ├── inputs/                        # Planta baixa original + fotos reais da vista
        ├── floorplan.json                 # Geometria aprovada
        ├── preview-2d.svg                 # Conferência 2D
        └── output/
            ├── <slug>.glb                 # Modelo 3D otimizado para Web/Mobile
            └── cameras.json               # Hotspots de navegação por cômodo
```

---

## Fluxo Operacional Mensal (Passo a Passo)
1. **Escolha do apartamento:** definir o empreendimento em construção da campanha do mês.
2. **Coleta de insumos:** planta baixa (imagem/PDF com ao menos 1 medida de referência), pé direito (ex.: `2.70 m`) e fotos reais tiradas da obra/drone para as vistas.
3. **Ativar a skill `maquete-virtual`:** o agente lê a planta, gera `floorplan.json` + `preview-2d.svg` e pede sua confirmação visual.
4. **Geração 3D automática:** Docker executa o Blender headless (`build_maquete.py`) e gera o `.glb` leve + `cameras.json`.
5. **Publicação na Landing Page:** publica em `https://bringover.duckdns.org/imovel/<slug>` e coloca o link no botão *"Saiba mais"* do anúncio no Meta Ads (Instagram/Facebook), na bio do Instagram e para envio no WhatsApp.

---

## Próximas Evoluções Planejadas (Fase LP-1)
- [ ] Criar componente `MaqueteViewer3D.tsx` (Three.js + `@react-three/fiber` ou `three` puro) no `web-frontend/` suportando **Modo Maquete (Orbit)** e **Modo Caminhar (Hotspots 1ª Pessoa)**.
- [ ] Criar rota pública `/imovel/:slug` no `web-frontend/` carregando `<slug>.glb`, `cameras.json`, fotos/vídeo do imóvel e formulário conectado ao `POST /api/public/leads/web-form`.
- [ ] Opcional: suporte a panoramas **360° renderizados em Cycles/EEVEE** pelo mesmo script Blender para tour fotorealista ultra-rápido no 4G.
