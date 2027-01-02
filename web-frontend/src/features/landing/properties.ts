export interface PropertyPhoto {
  url: string;
  caption: string;
}

export interface PropertyLandingConfig {
  slug: string;
  title: string;
  subtitle: string;
  developer: string;
  location: string;
  neighborhood: string;
  cityState: string;
  badge: string;
  ceilingHeight: string;
  areaLabel: string;
  bedroomsLabel: string;
  highlights: string[];
  description: string;
  glbUrl: string;
  camerasUrl: string;
  preview2dUrl: string;
  photos: PropertyPhoto[];
  brokerName: string;
  brokerRole: string;
  brokerWhatsappDigits: string;
  brokerWhatsappDisplay: string;
  campaignName: string;
  propertyInterestType: string;
  targetRegion: string;
}

export const PROPERTIES_CATALOG: Record<string, PropertyLandingConfig> = {
  'barra-view-final-02-torre-mar': {
    slug: 'barra-view-final-02-torre-mar',
    title: 'Barra View Residences',
    subtitle: 'Final 02 — Torre Mar • Frente Mar',
    developer: 'Santer Empreendimentos',
    location: 'Praia do Tabuleiro — Frente Mar',
    neighborhood: 'Praia do Tabuleiro',
    cityState: 'Barra Velha - SC',
    badge: 'Frente Mar • Tour 3D com Vista Real',
    ceilingHeight: '2,75 m',
    areaLabel: '3 Dormitórios (1 Suíte)',
    bedroomsLabel: '1 Suíte Master + 2 Dormitórios',
    highlights: [
      'Frente mar na Praia do Tabuleiro, Barra Velha - SC',
      'Sacada Gourmet ampla (2,50 m × 5,55 m) com churrasqueira e vista definitiva',
      'Living integrado à cozinha e jantar com porta-janela panorâmica de 4,90 m',
      'Suíte Master espaçosa (3,25 m × 4,70 m) + 2 dormitórios',
      'Pé-direito de 2,75 m com excelente iluminação e ventilação natural',
      'Padrão construtivo Santer Empreendimentos',
    ],
    description:
      'Explore cada ambiente do Final 02 da Torre Mar em 3D interativo. Alterne entre a visão maquete completa e o passeio em 1ª pessoa pela sala, cozinha, quartos e sacada gourmet com a vista real para o mar da Praia do Tabuleiro.',
    glbUrl: '/maquetes/barra-view-final-02-torre-mar/barra-view-final-02-torre-mar.glb',
    camerasUrl: '/maquetes/barra-view-final-02-torre-mar/cameras.json',
    preview2dUrl: '/maquetes/barra-view-final-02-torre-mar/preview-2d.svg',
    photos: [
      {
        url: '/maquetes/barra-view-final-02-torre-mar/vista-mar-frontal.jpg',
        caption: 'Vista real frontal para o mar a partir da sacada',
      },
      {
        url: '/maquetes/barra-view-final-02-torre-mar/vista-sacada-canto.jpg',
        caption: 'Vista panorâmica em L com guarda-corpo de vidro',
      },
      {
        url: '/maquetes/barra-view-final-02-torre-mar/vista-orla-lateral.jpg',
        caption: 'Vista real da orla da Praia do Tabuleiro, Barra Velha - SC',
      },
    ],
    brokerName: 'Viviane Silveira',
    brokerRole: 'Corretora de Imóveis',
    brokerWhatsappDigits: '5547997405477',
    brokerWhatsappDisplay: '(47) 99740-5477',
    campaignName: 'Barra View Residences - Final 02 Torre Mar',
    propertyInterestType: 'Apartamento 3 Dormitórios Frente Mar',
    targetRegion: 'Praia do Tabuleiro - Barra Velha/SC',
  },
};
