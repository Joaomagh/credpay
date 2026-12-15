// Gera src/app/icon-shapes.ts a partir de icons.json (desenhos originais, traço único).
// Uso: node icons/generate.mjs  (a partir de frontend/)
import { readFileSync, writeFileSync } from 'node:fs';

const source = JSON.parse(readFileSync(new URL('./icons.json', import.meta.url), 'utf8'));
const keys = { path: ['d'], circle: ['cx', 'cy', 'r'], rect: ['x', 'y', 'width', 'height', 'rx'] };
const icons = {};
for (const icon of source.icons) {
  icons[icon.name] = icon.shapes.map(shape => {
    const allowed = keys[shape.type];
    if (!allowed) throw new Error(`${icon.name}: forma ${shape.type} não suportada`);
    return Object.fromEntries([['type', shape.type], ...allowed.filter(key => key in shape).map(key => [key, shape[key]])]);
  });
}
const body = Object.entries(icons).map(([name, shapes]) => `  '${name}': ${JSON.stringify(shapes)}`).join(',\n');
writeFileSync(new URL('../src/app/icon-shapes.ts', import.meta.url),
  `// Gerado por icons/generate.mjs a partir de icons/icons.json. Não editar à mão.\n`
  + `export type IconShape =\n  | { type: 'path'; d: string }\n  | { type: 'circle'; cx: number; cy: number; r: number }\n`
  + `  | { type: 'rect'; x: number; y: number; width: number; height: number; rx?: number };\n\n`
  + `export const ICONS: Record<string, readonly IconShape[]> = {\n${body}\n};\n`);
