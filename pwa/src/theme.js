import { createTheme } from '@mui/material/styles'

// The two palettes of the Android app (ui/Theme.kt): a worn leather tome, and parchment.
const PALETTES = {
  dark: {
    red: '#d9482b', bg: '#17130f', paper: '#241e18', bar: '#0f0c09', onbar: '#f3e7ce', line: '#4a3b2a', divider: '#6b5636', gold: '#c9a44c',
    ink: '#f1e6d2', muted: '#b3a48c', tag: '#3a3026', warn: '#ffa726', danger: '#f44336', error: '#3b1e1a',
  },
  light: {
    red: '#922610', bg: '#f3e7ce', paper: '#fbf4e2', bar: '#58180d', onbar: '#f8eed8', line: '#d6be8a', divider: '#b8955a', gold: '#9c7a2b',
    ink: '#2b1d12', muted: '#6a5641', tag: '#eadbb8', warn: '#b26a00', danger: '#b3261e', error: '#f6d5cc',
  },
}

const svg = (size, body) => `url("data:image/svg+xml,${encodeURIComponent(`<svg xmlns='http://www.w3.org/2000/svg' width='${size}' height='${size}'>${body}</svg>`)}")`

/** Frame with scooped corners and a double line, cut in nine by `border-image` (12 px, so the corners have to fit in that). `studs`: diamonds in the corners. */
function frame(fill, line, studs) {
  const scoop = (i, r, attrs) => {
    const a = i, b = 36 - i
    return `<path d='M${a + r} ${a}H${b - r}A${r} ${r} 0 0 0 ${b} ${a + r}V${b - r}A${r} ${r} 0 0 0 ${b - r} ${b}H${a + r}A${r} ${r} 0 0 0 ${a} ${b - r}V${a + r}A${r} ${r} 0 0 0 ${a + r} ${a}Z' ${attrs}/>`
  }
  const stud = (x, y) => `<path d='M${x} ${y - 2.5}l2.5 2.5l-2.5 2.5l-2.5 -2.5Z' fill='${line}'/>`
  return svg(36, scoop(0.75, 10, `fill='${fill}' stroke='${line}' stroke-width='1.5'`) + scoop(4, 8, `fill='none' stroke='${line}' stroke-opacity='.35' stroke-width='.75'`) +
    (studs ? stud(3.2, 3.2) + stud(32.8, 3.2) + stud(3.2, 32.8) + stud(32.8, 32.8) : ''))
}

/** Button plate with cut corners and an inner line, cut in nine at 7 px. */
function plate(fill, line) {
  const cut = (i, c, attrs) => {
    const a = i, b = 24 - i
    return `<path d='M${a + c} ${a}H${b - c}L${b} ${a + c}V${b - c}L${b - c} ${b}H${a + c}L${a} ${b - c}V${a + c}Z' ${attrs}/>`
  }
  return svg(24, cut(0.6, 6, `fill='${fill}' stroke='${line}' stroke-width='1.2'`) + cut(3, 4, `fill='none' stroke='${line}' stroke-opacity='.35' stroke-width='.6'`))
}

/** Puts the palette on the page as CSS variables, for index.css. */
export function applyPalette(mode) {
  const p = PALETTES[mode]
  const root = document.documentElement
  for (const [k, v] of Object.entries(p)) root.style.setProperty('--' + k, v)
  const images = {
    frame: frame(p.paper, p.divider), 'frame-strong': frame(p.paper, p.gold, true),
    'plate-filled': plate(p.red, p.gold), 'plate-plain': plate(p.paper, p.divider), 'plate-off': plate(p.tag, p.line),
    'plate-red': plate(p.paper, p.red), 'plate-danger': plate(p.paper, p.danger), 'plate-gold': plate(p.paper, p.gold),
  }
  for (const [k, v] of Object.entries(images)) root.style.setProperty('--' + k, v)
  root.style.colorScheme = mode
  document.querySelector('meta[name=theme-color]')?.setAttribute('content', p.bar)
}

export const HEADING = "'Noto Serif', Georgia, 'Times New Roman', serif"
const BODY = "Roboto, 'Segoe UI', system-ui, sans-serif"

export function makeTheme(mode) {
  const p = PALETTES[mode]
  return createTheme({
    palette: {
      mode, primary: { main: p.red, contrastText: '#fff8ec' }, secondary: { main: p.gold }, warning: { main: p.warn }, error: { main: p.danger },
      background: { default: p.bg, paper: p.paper }, text: { primary: p.ink, secondary: p.muted }, divider: p.line,
    },
    typography: { fontFamily: BODY },
    shape: { borderRadius: 4 },
    components: {
      MuiPaper: { styleOverrides: { root: { backgroundImage: 'none' } } },
      MuiDialogTitle: { styleOverrides: { root: { fontFamily: HEADING, fontWeight: 700 } } },
      MuiTab: { styleOverrides: { root: { fontFamily: HEADING, fontWeight: 700, letterSpacing: '.08em', minWidth: 0, '@media (max-width:600px)': { fontSize: '.67rem', letterSpacing: 0, padding: '12px 4px' } } } },
      MuiTextField: { defaultProps: { size: 'small', fullWidth: true } },
    },
  })
}
