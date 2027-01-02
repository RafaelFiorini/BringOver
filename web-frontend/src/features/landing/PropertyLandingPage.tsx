import { FormEvent, useMemo, useState } from 'react';
import { useParams, useSearchParams } from 'react-router-dom';
import {
  Building2,
  CheckCircle2,
  Compass,
  MapPin,
  MessageCircle,
  Ruler,
  Send,
  Sparkles,
  Waves,
} from 'lucide-react';
import { PROPERTIES_CATALOG } from './properties';
import { MaqueteViewer3D } from './MaqueteViewer3D';

function formatBrPhone(raw: string): string {
  const digits = raw.replace(/\D/g, '').slice(0, 11);
  if (digits.length <= 2) return digits;
  if (digits.length <= 7) return `(${digits.slice(0, 2)}) ${digits.slice(2)}`;
  return `(${digits.slice(0, 2)}) ${digits.slice(2, 7)}-${digits.slice(7)}`;
}

export function PropertyLandingPage() {
  const { slug } = useParams<{ slug: string }>();
  const [searchParams] = useSearchParams();
  const property = useMemo(
    () => (slug && PROPERTIES_CATALOG[slug]) || PROPERTIES_CATALOG['barra-view-final-02-torre-mar'],
    [slug],
  );

  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [selectedPhoto, setSelectedPhoto] = useState<string | null>(null);

  const whatsappDirectUrl = useMemo(() => {
    const text = encodeURIComponent(
      `Olá ${property.brokerName}! Vi a maquete 3D do ${property.title} (${property.subtitle}) na ${property.location} e gostaria de receber mais informações e valores.`,
    );
    return `https://wa.me/${property.brokerWhatsappDigits}?text=${text}`;
  }, [property]);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setFormError(null);

    const digits = phone.replace(/\D/g, '');
    if (fullName.trim().length < 2) {
      setFormError('Por favor, informe seu nome.');
      return;
    }
    if (digits.length < 10) {
      setFormError('Informe um WhatsApp válido com DDD (ex.: 47 99999-9999).');
      return;
    }

    setSubmitting(true);
    try {
      const res = await fetch('/api/public/leads/landing-page', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          fullName: fullName.trim(),
          phone: digits,
          email: email.trim() || null,
          campaignName: searchParams.get('utm_campaign') || property.campaignName,
          propertyInterestType: property.propertyInterestType,
          targetRegion: property.targetRegion,
          utmSource: searchParams.get('utm_source') || 'landing_page_3d',
          utmMedium: searchParams.get('utm_medium') || 'direct',
          utmCampaign: searchParams.get('utm_campaign') || property.slug,
          pageUrl: window.location.href,
          extraFields: {
            propertySlug: property.slug,
            brokerName: property.brokerName,
          },
        }),
      });

      if (!res.ok) {
        const body = await res.json().catch(() => null);
        throw new Error(body?.message || 'Não foi possível enviar seu cadastro. Tente novamente.');
      }
      setSubmitted(true);
    } catch (err) {
      setFormError(err instanceof Error ? err.message : 'Erro ao enviar contato.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      {/* Top Header */}
      <header className="sticky top-0 z-30 border-b border-slate-200/80 bg-white/90 backdrop-blur">
        <div className="mx-auto flex max-w-7xl items-center justify-between px-4 py-3 sm:px-6">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-sky-600 to-slate-900 text-white shadow-sm">
              <Waves className="h-5 w-5" />
            </div>
            <div>
              <p className="text-sm font-bold leading-tight text-slate-900">{property.title}</p>
              <p className="text-xs text-slate-500">{property.cityState}</p>
            </div>
          </div>

          <a
            href="#contato"
            className="inline-flex items-center gap-2 rounded-full bg-emerald-600 px-4 py-2 text-xs font-semibold text-white shadow-sm transition hover:bg-emerald-700 sm:text-sm"
          >
            <MessageCircle className="h-4 w-4" />
            Falar com {property.brokerName.split(' ')[0]}
          </a>
        </div>
      </header>

      {/* Hero Section */}
      <section className="relative overflow-hidden bg-gradient-to-b from-slate-900 via-slate-900 to-sky-950 text-white">
        <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:py-14">
          <div className="max-w-3xl">
            <span className="inline-flex items-center gap-1.5 rounded-full border border-sky-400/30 bg-sky-500/15 px-3 py-1 text-xs font-semibold text-sky-200">
              <Sparkles className="h-3.5 w-3.5" />
              {property.badge}
            </span>
            <h1 className="mt-4 text-3xl font-extrabold tracking-tight sm:text-5xl">
              {property.title}
            </h1>
            <p className="mt-2 text-lg font-medium text-sky-300 sm:text-xl">{property.subtitle}</p>
            <p className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-slate-300">
              <span className="inline-flex items-center gap-1.5">
                <MapPin className="h-4 w-4 text-sky-400" />
                {property.location} • {property.cityState}
              </span>
              <span className="inline-flex items-center gap-1.5">
                <Building2 className="h-4 w-4 text-sky-400" />
                {property.developer}
              </span>
            </p>
            <p className="mt-4 text-sm leading-relaxed text-slate-300 sm:text-base">
              {property.description}
            </p>
          </div>

          {/* Quick Spec Pills */}
          <div className="mt-6 grid grid-cols-2 gap-3 sm:grid-cols-4">
            <div className="rounded-xl border border-white/10 bg-white/5 p-3.5 backdrop-blur">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-sky-300">Tipologia</p>
              <p className="mt-1 text-sm font-bold text-white">{property.areaLabel}</p>
            </div>
            <div className="rounded-xl border border-white/10 bg-white/5 p-3.5 backdrop-blur">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-sky-300">Pé-direito</p>
              <p className="mt-1 flex items-center gap-1 text-sm font-bold text-white">
                <Ruler className="h-4 w-4 text-sky-400" />
                {property.ceilingHeight}
              </p>
            </div>
            <div className="rounded-xl border border-white/10 bg-white/5 p-3.5 backdrop-blur">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-sky-300">Localização</p>
              <p className="mt-1 text-sm font-bold text-white">{property.neighborhood}</p>
            </div>
            <div className="rounded-xl border border-white/10 bg-white/5 p-3.5 backdrop-blur">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-sky-300">Posição</p>
              <p className="mt-1 flex items-center gap-1 text-sm font-bold text-white">
                <Compass className="h-4 w-4 text-sky-400" />
                Frente Mar
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* Main Content: 3D Maquete + Lead Form */}
      <main className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:py-12">
        <div className="grid gap-8 lg:grid-cols-12">
          {/* Interactive 3D Maquete */}
          <div className="lg:col-span-8">
            <div className="mb-3 flex items-center justify-between">
              <h2 className="text-xl font-bold text-slate-900">Maquete Virtual Navegável 3D</h2>
              <span className="rounded-full bg-sky-100 px-3 py-1 text-xs font-semibold text-sky-800">
                Vista Real Integrada
              </span>
            </div>
            <MaqueteViewer3D glbUrl={property.glbUrl} camerasUrl={property.camerasUrl} />

            {/* Real View Photos Gallery */}
            <div className="mt-10">
              <h3 className="text-lg font-bold text-slate-900">Fotos Reais da Vista do Apartamento</h3>
              <p className="mt-1 text-sm text-slate-600">
                Registros reais feitos a partir do empreendimento na Praia do Tabuleiro, Barra Velha - SC.
              </p>
              <div className="mt-4 grid gap-4 sm:grid-cols-3">
                {property.photos.map((photo) => (
                  <button
                    key={photo.url}
                    type="button"
                    onClick={() => setSelectedPhoto(photo.url)}
                    className="group overflow-hidden rounded-xl border border-slate-200 bg-white text-left shadow-sm transition hover:shadow-md"
                  >
                    <div className="aspect-[4/5] w-full overflow-hidden bg-slate-100">
                      <img
                        src={photo.url}
                        alt={photo.caption}
                        className="h-full w-full object-cover transition duration-300 group-hover:scale-105"
                      />
                    </div>
                    <p className="p-3 text-xs font-medium text-slate-700">{photo.caption}</p>
                  </button>
                ))}
              </div>
            </div>

            {/* Highlights & 2D Floorplan */}
            <div className="mt-10 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
              <h3 className="text-lg font-bold text-slate-900">Destaques do Final 02 — Torre Mar</h3>
              <ul className="mt-4 grid gap-3 sm:grid-cols-2">
                {property.highlights.map((item) => (
                  <li key={item} className="flex items-start gap-2.5 text-sm text-slate-700">
                    <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
                    <span>{item}</span>
                  </li>
                ))}
              </ul>
            </div>
          </div>

          {/* Sticky Lead Capture Card */}
          <aside id="contato" className="lg:col-span-4">
            <div className="sticky top-20 rounded-2xl border border-slate-200 bg-white p-6 shadow-lg">
              <div className="border-b border-slate-100 pb-4">
                <p className="text-xs font-bold uppercase tracking-wider text-sky-700">
                  Atendimento Exclusivo
                </p>
                <h3 className="mt-1 text-xl font-extrabold text-slate-900">
                  Receba tabela e condições especiais
                </h3>
                <p className="mt-1 text-sm text-slate-600">
                  Cadastre seu contato para falar diretamente com{' '}
                  <strong className="text-slate-900">{property.brokerName}</strong>.
                </p>
              </div>

              {submitted ? (
                <div className="mt-5 rounded-xl border border-emerald-200 bg-emerald-50 p-5 text-center">
                  <CheckCircle2 className="mx-auto h-10 w-10 text-emerald-600" />
                  <h4 className="mt-2 text-base font-bold text-emerald-900">
                    Recebemos seu contato!
                  </h4>
                  <p className="mt-1 text-sm text-emerald-800">
                    {property.brokerName} já foi notificada e entrará em contato em instantes. Se
                    preferir, chame agora mesmo no WhatsApp:
                  </p>
                  <a
                    href={whatsappDirectUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="mt-4 inline-flex w-full items-center justify-center gap-2 rounded-xl bg-emerald-600 px-4 py-3 text-sm font-bold text-white shadow-sm transition hover:bg-emerald-700"
                  >
                    <MessageCircle className="h-4 w-4" />
                    Chamar {property.brokerName.split(' ')[0]} no WhatsApp
                  </a>
                </div>
              ) : (
                <form onSubmit={handleSubmit} className="mt-5 space-y-4">
                  <div>
                    <label className="block text-xs font-semibold text-slate-700">
                      Seu nome completo *
                    </label>
                    <input
                      type="text"
                      required
                      value={fullName}
                      onChange={(e) => setFullName(e.target.value)}
                      placeholder="Ex.: Carlos Eduardo"
                      className="mt-1 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm outline-none transition focus:border-sky-500 focus:ring-2 focus:ring-sky-500/20"
                    />
                  </div>

                  <div>
                    <label className="block text-xs font-semibold text-slate-700">
                      WhatsApp (com DDD) *
                    </label>
                    <input
                      type="tel"
                      required
                      value={phone}
                      onChange={(e) => setPhone(formatBrPhone(e.target.value))}
                      placeholder="(47) 99999-9999"
                      className="mt-1 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm outline-none transition focus:border-sky-500 focus:ring-2 focus:ring-sky-500/20"
                    />
                  </div>

                  <div>
                    <label className="block text-xs font-semibold text-slate-700">
                      E-mail (opcional)
                    </label>
                    <input
                      type="email"
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                      placeholder="seu@email.com"
                      className="mt-1 w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm outline-none transition focus:border-sky-500 focus:ring-2 focus:ring-sky-500/20"
                    />
                  </div>

                  {formError && (
                    <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs font-medium text-red-700">
                      {formError}
                    </div>
                  )}

                  <button
                    type="submit"
                    disabled={submitting}
                    className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-sky-600 px-4 py-3 text-sm font-bold text-white shadow-sm transition hover:bg-sky-700 disabled:opacity-60"
                  >
                    <Send className="h-4 w-4" />
                    {submitting ? 'Enviando...' : 'Quero receber valores e disponibilidade'}
                  </button>
                </form>
              )}

              {/* Broker Info + Direct WhatsApp */}
              <div className="mt-6 rounded-xl bg-slate-50 p-4">
                <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                  Corretora Responsável
                </p>
                <p className="mt-1 text-base font-bold text-slate-900">{property.brokerName}</p>
                <p className="text-xs text-slate-600">
                  {property.brokerRole} • {property.cityState}
                </p>
                <a
                  href={whatsappDirectUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="mt-3 inline-flex w-full items-center justify-center gap-2 rounded-xl border border-emerald-600/30 bg-emerald-50 px-3.5 py-2.5 text-xs font-bold text-emerald-800 transition hover:bg-emerald-100"
                >
                  <MessageCircle className="h-4 w-4 text-emerald-600" />
                  WhatsApp: {property.brokerWhatsappDisplay}
                </a>
              </div>
            </div>
          </aside>
        </div>
      </main>

      {/* Lightbox for real view photos */}
      {selectedPhoto && (
        <div
          onClick={() => setSelectedPhoto(null)}
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-4"
        >
          <img
            src={selectedPhoto}
            alt="Vista real"
            className="max-h-[90vh] max-w-full rounded-xl object-contain shadow-2xl"
          />
        </div>
      )}

      {/* Footer */}
      <footer className="border-t border-slate-200 bg-white py-6 text-center text-xs text-slate-500">
        {property.title} • {property.location}, {property.cityState} • Atendimento por{' '}
        {property.brokerName} ({property.brokerWhatsappDisplay})
      </footer>
    </div>
  );
}
