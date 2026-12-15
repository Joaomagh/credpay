import source from '../../icons/icons.json';

// Desenhos originais em icons/icons.json (gerados com a skill generate-icons); lidos no build.
export type IconShape =
  | { type: 'path'; d: string }
  | { type: 'circle'; cx: number; cy: number; r: number }
  | { type: 'rect'; x: number; y: number; width: number; height: number; rx?: number };

export const ICONS: Record<string, readonly IconShape[]> =
  Object.fromEntries(source.icons.map(icon => [icon.name, icon.shapes as unknown as IconShape[]]));
