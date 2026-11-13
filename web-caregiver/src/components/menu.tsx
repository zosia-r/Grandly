import { Link } from 'react-router-dom';

// The popover panel of a header/sidebar dropdown (senior switcher, account menu)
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

// A dropdown row with an icon tile; a link when `to` is given, a button otherwise
export const MenuAction = ({
  icon,
  label,
  to,
  onClick,
  tone = 'default',
  className = '',
}: {
  icon: React.ReactNode;
  label: string;
  to?: string;
  onClick?: () => void;
  tone?: keyof typeof toneClass;
  className?: string;
}) => {
  const classes = `w-full flex items-center gap-3 px-3 py-3 text-sm font-medium text-left cursor-pointer transition-colors ${toneClass[tone].row} ${className}`;
  const content = (
    <>
      <div className={`flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-full ${toneClass[tone].tile}`}>
        {icon}
      </div>
      {label}
    </>
  );

  return to ? (
    <Link to={to} onClick={onClick} className={classes}>
      {content}
    </Link>
  ) : (
    <button type="button" onClick={onClick} className={classes}>
      {content}
    </button>
  );
};
