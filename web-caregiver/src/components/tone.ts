// ============================================================
// BRAND
// ============================================================
export const brand = {
  dark: '#3A1A5C',
  mid: '#6B4D8C',
  accent: '#8873AD',
  soft: '#F2F0F8',
  softBorder: '#E3DEF0',
};

export type Tone = 'red' | 'amber' | 'green' | 'blue' | 'purple' | 'pink' | 'gray' | 'darkPurple' | 'lightPurple' | 'mauve' | 'periwinkle';

const toneMap: Record<
  Tone,
  { dot: string; solidBg: string; solidText: string; softBg: string; softText: string; softBorder: string }> = {
  red: { dot: 'bg-rose-500', solidBg: 'bg-rose-500', solidText: 'text-white', softBg: 'bg-rose-50', softText: 'text-rose-600', softBorder: 'border-rose-100' },
  amber: { dot: 'bg-amber-500', solidBg: 'bg-amber-500', solidText: 'text-white', softBg: 'bg-amber-50', softText: 'text-amber-600', softBorder: 'border-amber-100' },
  green: { dot: 'bg-emerald-500', solidBg: 'bg-emerald-500', solidText: 'text-white', softBg: 'bg-emerald-50', softText: 'text-emerald-600', softBorder: 'border-emerald-100' },
  blue: { dot: 'bg-sky-500', solidBg: 'bg-sky-500', solidText: 'text-white', softBg: 'bg-sky-50', softText: 'text-sky-600', softBorder: 'border-sky-100' },
  pink: { dot: 'bg-pink-500', solidBg: 'bg-pink-500', solidText: 'text-white', softBg: 'bg-pink-50', softText: 'text-pink-600', softBorder: 'border-pink-100' },
  purple: { dot: 'bg-[#8873AD]', solidBg: 'bg-[#6B4D8C]', solidText: 'text-white', softBg: 'bg-[#F2F0F8]', softText: 'text-[#8873AD]', softBorder: 'border-[#E3DEF0]' },
  gray: { dot: 'bg-gray-400', solidBg: 'bg-gray-400', solidText: 'text-white', softBg: 'bg-gray-100', softText: 'text-gray-500', softBorder: 'border-gray-200' },
  darkPurple: { dot: 'bg-[#3A1A5C]', solidBg: 'bg-[#3A1A5C]', solidText: 'text-white', softBg: 'bg-[#F2F0F8]', softText: 'text-[#3A1A5C]', softBorder: 'border-[#E3DEF0]' },
  lightPurple: { dot: 'bg-[#8873AD]', solidBg: 'bg-[#8873AD]', solidText: 'text-white', softBg: 'bg-[#F2F0F8]', softText: 'text-[#8873AD]', softBorder: 'border-[#E3DEF0]' },
  mauve: { dot: 'bg-[#D1799F]', solidBg: 'bg-[#D1799F]', solidText: 'text-white', softBg: 'bg-[#FBEAF2]', softText: 'text-[#B84E7E]', softBorder: 'border-[#F5D5E3]' },
  periwinkle: { dot: 'bg-[#7A8CE0]', solidBg: 'bg-[#7A8CE0]', solidText: 'text-white', softBg: 'bg-[#ECF0FD]', softText: 'text-[#4F63C4]', softBorder: 'border-[#D5DCF7]' },
};

export const getTone = (tone: Tone) => toneMap[tone];

export const toneHex: Record<Tone, string> = {
  red: '#F43F5E',
  amber: '#F59E0B',
  green: '#10B981',
  blue: '#0EA5E9',
  purple: '#6B4D8C',
  pink: '#EC4899',
  gray: '#9CA3AF',
  darkPurple: '#3A1A5C',
  lightPurple: '#8873AD',
  mauve: '#D1799F',
  periwinkle: '#7A8CE0',
};
