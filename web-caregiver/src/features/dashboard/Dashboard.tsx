
export const Dashboard = () => {
    return (
    <div className="max-w-7xl mx-auto flex flex-col gap-6">

        {/* HEADING */}
        <div>
        <h1 className="text-2xl font-bold text-gray-800">Dzień dobry, Opiekunie</h1>
        <p className="text-gray-500 mt-1">Przegląd stanu Jana Kowalskiego — środa, 2 września 2026</p>
        </div>

        {/* MAIN GRID */}
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">

        {/* LEFT COLUMN */}
        <div className="lg:col-span-2 flex flex-col gap-6">
        </div>

        {/* RIGHT COLUMN */}
        <div className="lg:col-span-1 flex flex-col gap-6">
        </div>

        </div>
    </div>
    );
};