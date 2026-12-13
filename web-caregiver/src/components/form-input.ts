// Input style of the modal forms and the login screen. An invalid field stays red while it has focus
export const modalInputClass = (hasError: boolean) =>
  `h-11 w-full rounded-xl border bg-[#FAF9FC] px-3.5 text-[15px] text-[#2A1045] placeholder:text-slate-400 outline-none transition-[border-color,background-color,box-shadow] duration-150 focus:bg-white focus:ring-4 ${
    hasError
      ? 'border-rose-500 bg-rose-50/60 ring-2 ring-rose-500/20 focus:border-rose-500 focus:ring-rose-500/20'
      : 'border-[#E3DEF0] hover:border-[#D2C8E6] focus:border-[#8873AD] focus:ring-[#8873AD]/15'
  }`;
