import { Link } from 'react-router-dom';

export const menuPanelClass = 'bg-white text-gray-800 rounded-xl shadow-lg ring-1 ring-black/5 overflow-hidden';

const toneClass = {
  default: {
    row: 'text-[#6B4D8C] hover:bg-[#F0EBF7]',
    tile: 'bg-[#F2F0F8] text-[#8873AD]',
  },
  danger: {
    row: 'text-rose-600 hover:bg-rose-50',
    tile: 'bg-rose-50 text-rose-600',
  },
};

export const MenuAction = ({
  icon,
  label,
  to,
  onClick,
  tone = 'default',
  className = '',
  trailing,
  role,
  checked,
}: {
  icon: React.ReactNode;
  label: string;
  to?: string;
  onClick?: () => void;
  tone?: keyof typeof toneClass;
  className?: string;
  // Shown at the right edge of the row, e.g. a check mark of the selected option
  trailing?: React.ReactNode;
  role?: 'menuitem' | 'menuitemradio';
  // aria-checked of a menuitemradio
  checked?: boolean;
}) => {
  const classes = `w-full flex items-center gap-3 px-3 py-3 text-sm font-medium text-left cursor-pointer transition-colors ${toneClass[tone].row} ${className}`;
  const content = (
    <>
      <div className={`flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-full ${toneClass[tone].tile}`}>
        {icon}
      </div>
      <span className="flex-1 min-w-0">{label}</span>
      {trailing}
    </>
  );

  return to ? (
    <Link to={to} onClick={onClick} className={classes}>
      {content}
    </Link>
  ) : (
    <button type="button" role={role} aria-checked={role === 'menuitemradio' ? checked : undefined} onClick={onClick} className={classes}>
      {content}
    </button>
  );
};
