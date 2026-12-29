import { MovementState, VehicleSymbol } from '../types/viewtrack';
import { getStatusHex } from '../components/CommonComponents';

export function buildVehicleMarkerSvg(params: {
  symbol: VehicleSymbol;
  movementState: MovementState;
  isSelected: boolean;
  engineCut: boolean;
  course: number;
}): { html: string; size: number } {
  const { symbol, movementState, isSelected, engineCut, course } = params;
  const size = isSelected ? 54 : 44;
  const cx = size / 2;
  const cy = size / 2;
  const radius = size * 0.36;
  const statusColor = getStatusHex(movementState);
  const strokeWidth = isSelected ? 3.2 : 2.5;
  const s = radius * 0.65;

  let silhouette = '';
  if (symbol === VehicleSymbol.CAR) {
    const bw = s * 1.12;
    const bh = s * 1.9;
    silhouette = `
      <rect x="${cx - s * 0.56}" y="${cy - s * 0.95}" width="${bw}" height="${bh}" rx="${s * 0.34}" fill="#FFFFFF" />
      <polygon points="${cx - s * 0.42},${cy - s * 0.18} ${cx - s * 0.34},${cy - s * 0.52} ${cx + s * 0.34},${cy - s * 0.52} ${cx + s * 0.42},${cy - s * 0.18}" fill="#0D1724" />
      <rect x="${cx - s * 0.36}" y="${cy + s * 0.36}" width="${s * 0.72}" height="${s * 0.26}" rx="${s * 0.1}" fill="#0D1724" />
    `;
  } else if (symbol === VehicleSymbol.MOTORCYCLE) {
    silhouette = `
      <rect x="${cx - s * 0.14}" y="${cy - s * 1.0}" width="${s * 0.28}" height="${s * 0.5}" rx="${s * 0.08}" fill="#FFFFFF" />
      <rect x="${cx - s * 0.16}" y="${cy + s * 0.48}" width="${s * 0.32}" height="${s * 0.52}" rx="${s * 0.08}" fill="#FFFFFF" />
      <line x1="${cx - s * 0.62}" y1="${cy - s * 0.38}" x2="${cx + s * 0.62}" y2="${cy - s * 0.38}" stroke="#FFFFFF" stroke-width="2.6" stroke-linecap="round" />
      <rect x="${cx - s * 0.28}" y="${cy - s * 0.48}" width="${s * 0.56}" height="${s * 1.04}" rx="${s * 0.24}" fill="#FFFFFF" />
      <circle cx="${cx}" cy="${cy - s * 0.05}" r="${s * 0.2}" fill="#0D1724" />
      <circle cx="${cx}" cy="${cy - s * 0.05}" r="${s * 0.13}" fill="#FFFFFF" />
    `;
  } else {
    silhouette = `
      <rect x="${cx - s * 0.64}" y="${cy - s * 1.0}" width="${s * 1.28}" height="${s * 2.0}" rx="${s * 0.23}" fill="#FFFFFF" />
      <rect x="${cx - s * 0.5}" y="${cy - s * 0.72}" width="${s * 1.0}" height="${s * 0.34}" rx="${s * 0.1}" fill="#0D1724" />
      <rect x="${cx - s * 0.42}" y="${cy - s * 0.22}" width="${s * 0.1}" height="${s * 0.9}" rx="${s * 0.05}" fill="#0D1724" />
      <rect x="${cx + s * 0.32}" y="${cy - s * 0.22}" width="${s * 0.1}" height="${s * 0.9}" rx="${s * 0.05}" fill="#0D1724" />
      <rect x="${cx - s * 0.46}" y="${cy + s * 0.76}" width="${s * 0.92}" height="${s * 0.14}" rx="${s * 0.06}" fill="#0D1724" />
    `;
  }

  const halo = isSelected
    ? `<circle cx="${cx}" cy="${cy}" r="${size * 0.47}" fill="${statusColor}" fill-opacity="0.35" />`
    : '';

  const engineCutBadge = engineCut
    ? (() => {
        const bx = cx + radius * 0.72;
        const by = cy + radius * 0.72;
        return `
          <circle cx="${bx}" cy="${by}" r="5.5" fill="#EF4444" stroke="#FFFFFF" stroke-width="1.2" />
          <line x1="${bx - 2.3}" y1="${by - 2.3}" x2="${bx + 2.3}" y2="${by + 2.3}" stroke="#FFFFFF" stroke-width="1.5" stroke-linecap="round" />
        `;
      })()
    : '';

  const html = `
    <div style="width:${size}px;height:${size}px;display:flex;align-items:center;justify-content:center;filter:drop-shadow(0 2px 4px rgba(0,0,0,0.45));">
      <svg width="${size}" height="${size}" viewBox="0 0 ${size} ${size}" xmlns="http://www.w3.org/2000/svg">
        ${halo}
        <g transform="rotate(${course} ${cx} ${cy})">
          <polygon points="${cx},${cy - radius - 5.5} ${cx - 5},${cy - radius + 1.5} ${cx + 5},${cy - radius + 1.5}" fill="${statusColor}" />
          <circle cx="${cx}" cy="${cy}" r="${radius}" fill="#0D1724" />
          <circle cx="${cx}" cy="${cy}" r="${radius - 1}" fill="none" stroke="${statusColor}" stroke-width="${strokeWidth}" />
          ${silhouette}
        </g>
        ${engineCutBadge}
      </svg>
    </div>
  `;

  return { html, size };
}

export function buildPinSvg(fillColorHex: string): { html: string; size: number } {
  const size = 24;
  const html = `
    <svg width="${size}" height="${size}" viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg">
      <circle cx="12" cy="12" r="8.5" fill="${fillColorHex}" stroke="#FFFFFF" stroke-width="2.5" />
    </svg>
  `;
  return { html, size };
}
