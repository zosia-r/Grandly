// Input style of the modal forms and the login screen
export const modalInputClass = (hasError: boolean) =>
  `h-11 w-full rounded-xl border bg-[#FAF9FC] px-3.5 text-[15px] text-[#2A1045] placeholder:text-slate-400 outline-none transition-[border-color,background-color,box-shadow] duration-150 focus:bg-white focus:ring-4 ${
    hasError
      ? 'border-[#6B4D8C] bg-[#F2F0F8]/60 ring-2 ring-[#8873AD]/30 focus:border-[#6B4D8C] focus:ring-[#8873AD]/30'
      : 'border-[#E3DEF0] hover:border-[#D2C8E6] focus:border-[#8873AD] focus:ring-[#8873AD]/15'
  }`;
