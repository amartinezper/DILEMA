import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { FilaResultado, NivelNota, ResultadosNovela, nivelDeNota } from './resultados';

type Fila = FilaResultado & { clave: string; numero: number; enunciadoTexto: string };

/** Tinta de cada nivel, la misma del seguimiento del docente. */
const TINTA: Record<NivelNota, string> = { Bajo: '#e5484d', 'Básico': '#f0a020', Alto: '#2a7bff', Superior: '#22a55a' };

/**
 * Resultados al terminar el caso, escritos sobre la hoja de la "Libreta del caso": la nota encerrada en un
 * óvalo a mano con el sello del nivel, post-its de aciertos, fallos y sin responder, el avance hacia la nota
 * máxima y una tarjeta por decisión con lo que se eligió y la retroalimentación. Solo muestra lo que recibe:
 * no calcula la nota ni si una opción es correcta. El nombre del nivel sale de la escala del reporte.
 *
 * Dentro del juego va sobre la hoja de la libreta del reproductor; con `hoja` dibuja su propia hoja (pantalla
 * "Ver resultados" del estudiante, fuera del juego).
 */
@Component({
  selector: 'app-resultados-novela',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[class.con-hoja]': 'hoja()', '[style.--tinta-nivel]': 'tinta()' },
  template: `
    @let r = resultados();
    <div class="rn">
      <header class="rn-cabeza">
        <p class="rn-rotulo">Caso terminado</p>
        @if (r.caso) { <h2 class="rn-caso">{{ r.caso }}</h2> }
        <p class="rn-saludo">¡Terminaste! Así te fue en tus decisiones…</p>
      </header>

      <section class="rn-resumen" aria-label="Resumen de tu desempeño">
        <div class="rn-nota" role="img" [attr.aria-label]="'Tu nota del caso: ' + coma(r.nota) + ' de 5,0. Nivel ' + nivel()">
          <svg class="rn-ovalo" viewBox="0 0 320 240" aria-hidden="true">
            <path pathLength="100" d="M70 52 C 120 12, 250 14, 288 82 C 318 140, 276 214, 170 222 C 84 228, 26 190, 30 128 C 32 98, 46 76, 62 62" />
          </svg>
          <span class="rn-sello" aria-hidden="true">Nivel {{ nivel() }}</span>
          <p class="rn-cifra" aria-hidden="true"><strong>{{ coma(r.nota) }}</strong><span>/ 5,0</span></p>
          <p class="rn-tu-nota" aria-hidden="true">tu nota del caso</p>
        </div>

        <div class="rn-derecha">
          <ul class="rn-postits">
            <li class="rn-postit rn-verde"><strong>{{ r.aciertos }}</strong><span>✓ Aciertos</span></li>
            <li class="rn-postit rn-naranja"><strong>{{ r.fallos }}</strong><span>✗ Fallos</span></li>
            <li class="rn-postit rn-amarillo"><strong>{{ r.sinResponder }}</strong><span>– Sin responder</span></li>
          </ul>
          <div class="rn-avance">
            <p><span>Tu avance hacia la nota máxima</span><span>{{ porcentaje() }} %</span></p>
            <div class="rn-barra" role="progressbar" aria-valuemin="0" aria-valuemax="100" [attr.aria-valuenow]="porcentaje()"
              aria-label="Avance hacia la nota máxima"><i [style.width.%]="porcentaje()"></i></div>
            <!-- Cortes de la escala: 3,0 Básico, 4,0 Alto, 4,6 Superior. -->
            <div class="rn-marcas" aria-hidden="true">
              <span style="left: 0">0</span><span style="left: 60%">3,0</span><span style="left: 80%">4,0</span>
              <span style="left: 92%">4,6</span><span style="left: 100%">5,0</span>
            </div>
          </div>
        </div>
      </section>

      <h3 class="rn-titulo">Lo que decidiste, una por una</h3>
      <ul class="rn-decisiones">
        @for (f of filas(); track f.clave) {
          <li class="rn-decision" [class.rn-bien]="f.acierto === true" [class.rn-mal]="f.acierto === false" [class.rn-sin]="f.acierto === null">
            <p class="rn-decision-cabeza">
              <span>Escena {{ f.numeroEscenario }} · Decisión {{ f.numero }}</span>
              <span class="rn-marca">
                @switch (f.acierto) { @case (true) { ✓ ¡Bien! } @case (false) { ✗ Repásala } @default { – Sin responder } }
              </span>
            </p>
            <p class="rn-pregunta">{{ f.enunciadoTexto }}</p>
            @if (f.elegida) { <p class="rn-elegiste">Elegiste: <b>{{ f.elegida }}</b></p> }
            @if (f.acierto === true && f.explicacionElegida) { <p class="rn-nota-docente">{{ f.explicacionElegida }}</p> }
            @if (f.acierto === false) {
              @if (f.explicacionElegida) { <p class="rn-nota-docente">{{ f.explicacionElegida }}</p> }
              @if (f.correcta) { <p class="rn-nota-docente">Mejor: {{ f.correcta }}</p> }
            }
            @if (f.acierto === null) {
              @if (f.correcta) { <p class="rn-nota-docente">La adecuada era: {{ f.correcta }}</p> }
              @if (f.explicacionCorrecta) { <p class="rn-nota-docente">{{ f.explicacionCorrecta }}</p> }
            }
          </li>
        }
      </ul>

      @if (r.retroalimentacion) {
        <section class="rn-comentario" aria-label="Comentario de tu docente">
          <p class="rn-comentario-titulo">Comentario de tu docente</p>
          <p class="rn-nota-docente">{{ r.retroalimentacion }}</p>
        </section>
      }

      <div class="rn-pie">
        @if (textoReiniciar()) { <button type="button" class="rn-enlace" (click)="reiniciar.emit()">{{ textoReiniciar() }}</button> }
        @if (textoCerrar()) { <button type="button" class="rn-boton" (click)="cerrar.emit()">{{ textoCerrar() }} ›</button> }
      </div>
    </div>
  `,
  styles: [`
    :host {
      display: block; --mano: 'Caveat', 'Segoe Print', cursive; --letra: 'Plus Jakarta Sans', Inter, 'Segoe UI', sans-serif;
      --azul: #1f4fd8; --gris: #6b7590; --renglon: #dfe7f7; --margen: #f2a7b6; --papel: #fdfcf8;
      font-family: var(--letra); color: #1c2541;
    }
    /* Fuera del juego ("Ver resultados"): la misma hoja de libreta, con su margen rojo y renglones. */
    :host(.con-hoja) { padding: 30px 40px 30px 118px; border-radius: 22px; border: 1px solid #e3e9f6; box-shadow: 0 18px 40px rgba(30, 60, 140, .16);
      background: linear-gradient(90deg, transparent 90px, var(--margen) 90px, var(--margen) 92px, transparent 92px),
        repeating-linear-gradient(180deg, transparent 0 31px, var(--renglon) 31px 32px), var(--papel); }
    .rn { display: grid; gap: 14px; max-width: 1120px; }
    p { margin: 0; }

    .rn-cabeza { display: grid; gap: 2px; }
    .rn-rotulo { font: 700 12.5px/1.2 var(--letra); letter-spacing: .14em; text-transform: uppercase; color: #6b7590; }
    .rn-caso { margin: 0; font: 700 clamp(2rem, 4vw, 52px)/1.1 var(--mano); color: var(--azul); }
    .rn-saludo { font: 500 1.6rem/1.2 var(--mano); color: #5b6478; }

    /* La nota "como la pone un profesor": número grande a mano, óvalo y sello del nivel en la tinta del nivel. */
    .rn-resumen { display: grid; grid-template-columns: minmax(260px, 1fr) minmax(0, 1.55fr); gap: 20px 34px; align-items: center; margin-top: 4px; }
    .rn-nota { position: relative; justify-self: center; width: min(100%, 360px); aspect-ratio: 4 / 3; display: grid; place-content: center; color: var(--tinta-nivel); }
    .rn-ovalo { position: absolute; inset: 0; width: 100%; height: 100%; transform: rotate(-6deg); overflow: visible; }
    .rn-ovalo path { fill: none; stroke: var(--tinta-nivel); stroke-width: 4; stroke-linecap: round; stroke-dasharray: 100; stroke-dashoffset: 0; vector-effect: non-scaling-stroke; }
    .rn-cifra { display: flex; align-items: baseline; gap: 4px; transform: rotate(-3deg); }
    .rn-cifra strong { font: 700 clamp(5.5rem, 11vw, 140px)/.9 var(--mano); }
    .rn-cifra span { font: 600 clamp(1.6rem, 3vw, 2.3rem)/1 var(--mano); }
    .rn-tu-nota { position: absolute; left: 22%; bottom: 8%; font: 600 1.6rem/1 var(--mano); transform: rotate(-6deg); }
    .rn-sello { position: absolute; top: 2%; right: -2%; padding: 6px 16px; border: 3px solid var(--tinta-nivel); border-radius: 10px;
      font: 800 1.05rem/1 var(--letra); letter-spacing: .14em; text-transform: uppercase; color: var(--tinta-nivel);
      background: rgba(253, 252, 248, .85); transform: rotate(12deg); }

    .rn-derecha { display: grid; gap: 18px; }
    .rn-postits { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 16px; }
    .rn-postit { position: relative; min-height: 128px; padding: 22px 16px 16px; display: grid; align-content: space-between; gap: 8px;
      box-shadow: 0 10px 20px rgba(20, 40, 90, .14); transform: rotate(-2deg); }
    .rn-postit:nth-child(2) { transform: rotate(1.5deg); }
    .rn-postit:nth-child(3) { transform: rotate(-1deg); }
    .rn-postit::before { content: ''; position: absolute; top: -9px; left: 50%; width: 64px; height: 18px; transform: translateX(-50%) rotate(-2deg);
      background: rgba(124, 163, 255, .5); }
    .rn-postit strong { font: 700 3.4rem/1 var(--mano); }
    .rn-postit span { font: 600 1.5rem/1.1 var(--mano); }
    .rn-verde { background: #d9f5e3; color: #17683d; }
    .rn-naranja { background: #ffe2d6; color: #b4401a; }
    .rn-amarillo { background: #fff4c4; color: #7a5a00; }

    .rn-avance p { display: flex; justify-content: space-between; font: 500 1.4rem/1.2 var(--mano); color: #4d5674; }
    .rn-barra { height: 16px; margin-top: 4px; border-radius: 999px; background: #e6ecf8; overflow: hidden; }
    .rn-barra i { display: block; height: 100%; border-radius: inherit;
      background: repeating-linear-gradient(-45deg, #2f6df6 0 10px, #5b8cff 10px 20px); }
    .rn-marcas { position: relative; height: 18px; margin-top: 6px; font: 600 11px/1 var(--letra); letter-spacing: .06em; text-transform: uppercase; color: #8a93a8; }
    .rn-marcas span { position: absolute; transform: translateX(-50%); white-space: nowrap; }
    .rn-marcas span:first-child { transform: none; }
    .rn-marcas span:last-child { transform: translateX(-100%); }

    .rn-titulo { margin: 18px 0 0; font: 700 34px/1.1 var(--mano); color: var(--azul); }
    .rn-decisiones { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px; }
    .rn-decision { position: relative; padding: 18px 20px 18px 26px; background: #fff; border: 1px solid #e3eaf6; border-radius: 16px;
      box-shadow: 0 6px 16px rgba(20, 40, 90, .06); display: grid; gap: 6px; align-content: start; }
    .rn-decision::before { content: ''; position: absolute; left: 0; top: 16px; bottom: 16px; width: 4px; border-radius: 0 4px 4px 0; background: #b9c2d6; }
    .rn-bien::before { background: #1f9a4f; }
    .rn-mal::before { background: #d92d3a; }
    .rn-decision-cabeza { display: flex; justify-content: space-between; align-items: baseline; gap: 10px;
      font: 700 11.5px/1.2 var(--letra); letter-spacing: .1em; text-transform: uppercase; color: #8a93a8; }
    .rn-marca { font: 700 1.6rem/1 var(--mano); letter-spacing: 0; text-transform: none; white-space: nowrap; color: #8a93a8; }
    .rn-bien .rn-marca { color: #17683d; }
    .rn-mal .rn-marca { color: #d92d3a; }
    .rn-pregunta { font: 700 14.5px/1.4 var(--letra); color: #16213e; }
    .rn-elegiste { font: 400 13.5px/1.4 var(--letra); color: #6b7590; }
    .rn-elegiste b { color: #1c2541; font-weight: 600; }
    .rn-nota-docente { font: 500 22px/1.25 var(--mano); color: var(--azul); }

    .rn-comentario { padding: 14px 18px; background: #fff4c4; box-shadow: 0 8px 18px rgba(90, 70, 0, .12); transform: rotate(-.6deg); max-width: 760px; }
    .rn-comentario-titulo { font: 700 1.5rem/1.1 var(--mano); color: #7a5a00; }

    .rn-pie { display: flex; justify-content: flex-end; align-items: center; gap: 22px; flex-wrap: wrap; margin-top: 10px; }
    .rn-enlace { border: 0; background: none; padding: 4px; cursor: pointer; font: 700 1.7rem/1 var(--mano); color: var(--azul);
      text-decoration: underline; text-decoration-thickness: 2px; text-underline-offset: 6px; }
    .rn-boton { border: 0; cursor: pointer; padding: 14px 32px; border-radius: 14px; background: #2f6df6; color: #fff; font: 700 1.9rem/1 var(--mano);
      box-shadow: 0 10px 22px rgba(47, 109, 246, .3); transform: rotate(-1.5deg); transition: transform .15s ease, background .15s ease; }
    .rn-boton:hover { background: #2459d8; transform: rotate(0) translateY(-2px); }
    .rn-enlace:focus-visible, .rn-boton:focus-visible { outline: 3px solid #9db8ff; outline-offset: 3px; }

    /* Entrada suave: el óvalo se dibuja, el sello cae con un rebote y los post-its aparecen uno tras otro. */
    @media (prefers-reduced-motion: no-preference) {
      .rn-ovalo path { animation: rn-dibujar .9s ease-out both; }
      .rn-sello { animation: rn-sellar .5s cubic-bezier(.2, 1.4, .4, 1) .7s both; }
      .rn-postit { animation: rn-pegar .35s ease-out both; }
      .rn-postit:nth-child(1) { animation-delay: .35s; }
      .rn-postit:nth-child(2) { animation-delay: .5s; }
      .rn-postit:nth-child(3) { animation-delay: .65s; }
    }
    @keyframes rn-dibujar { from { stroke-dashoffset: 100; } }
    @keyframes rn-sellar { from { opacity: 0; transform: rotate(12deg) translateY(-24px) scale(1.4); } }
    @keyframes rn-pegar { from { opacity: 0; translate: 0 12px; } }

    /* Pantallas angostas o celular en horizontal (poca altura): decisiones en una columna. */
    @media (max-width: 900px), (max-height: 520px) {
      .rn-decisiones { grid-template-columns: minmax(0, 1fr); }
      .rn-resumen { grid-template-columns: minmax(220px, .9fr) minmax(0, 1.5fr); gap: 14px 20px; }
      .rn-nota { width: min(100%, 280px); }
      .rn-postit { min-height: 104px; }
      .rn-postit strong { font-size: 2.8rem; }
      .rn-postit span { font-size: 1.3rem; }
    }
    @media (max-width: 640px) {
      .rn-resumen { grid-template-columns: minmax(0, 1fr); }
      .rn-postits { gap: 10px; }
      .rn-postit { padding: 18px 10px 12px; }
      :host(.con-hoja) { padding: 20px 14px; background: repeating-linear-gradient(180deg, transparent 0 31px, var(--renglon) 31px 32px), var(--papel); }
    }
  `]
})
export class ResultadosNovelaComponent {
  readonly resultados = input.required<ResultadosNovela>();
  /** Texto del enlace secundario ("Volver a empezar"); vacío = sin enlace. */
  readonly textoReiniciar = input<string | null>('Volver a empezar');
  /** Texto del botón principal ("Cerrar", "Volver al panel"); vacío = sin botón. */
  readonly textoCerrar = input<string | null>(null);
  /** Dibuja su propia hoja de libreta (fuera del juego). */
  readonly hoja = input(false);
  readonly reiniciar = output<void>();
  readonly cerrar = output<void>();

  readonly nivel = computed(() => nivelDeNota(this.resultados().nota));
  readonly tinta = computed(() => TINTA[this.nivel()]);
  readonly porcentaje = computed(() => Math.max(0, Math.min(100, Math.round(this.resultados().nota / 5 * 100))));

  readonly filas = computed((): Fila[] => this.resultados().preguntas.map((f, i) => ({
    ...f, clave: `${f.numeroEscenario}-${f.numeroPregunta}`, numero: i + 1, enunciadoTexto: textoPlano(f.enunciado)
  })));

  /** Número con coma decimal (4,3 · 0,8 · 1,6). */
  coma(n: number): string {
    return (Math.round(n * 10) / 10).toFixed(1).replace('.', ',');
  }
}

/** El enunciado viene en HTML del editor; en la lista se muestra como texto. */
function textoPlano(html: string): string {
  if (typeof document === 'undefined') return html.replace(/<[^>]*>/g, ' ').replace(/\s+/g, ' ').trim();
  // DOMParser crea un documento inerte: no carga imágenes ni ejecuta atributos del HTML.
  const d = new DOMParser().parseFromString(html, 'text/html');
  return (d.body.textContent ?? '').replace(/\s+/g, ' ').trim();
}
