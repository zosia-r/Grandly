import { useState } from 'react';
import { Modal, SecondaryButton, DangerButton, TextInput } from '../../components/ui';
import { getSeniorFullName, type Senior } from './seniors-data';

const DELETED_DATA = [
  'przypomnienia i leki',
  'wydarzenia w kalendarzu',
  'powiadomienia',
  'dane telemetryczne',
  'nagrania audio',
];

// Deleting is enabled only once the senior's full name is typed in
export const DeleteSeniorDialog = ({
  senior,
  onConfirm,
  onClose,
}: {
  senior: Senior;
  onConfirm: () => void;
  onClose: () => void;
}) => {
  const [confirmation, setConfirmation] = useState('');
  const fullName = getSeniorFullName(senior);
  const isConfirmed = confirmation.trim() === fullName;

  return (
    <Modal onClose={onClose} labelledBy="delete-senior-title" contentClassName="p-8">
      <form
        className="flex flex-col gap-5"
        onSubmit={(event) => {
          event.preventDefault();
          if (isConfirmed) onConfirm();
        }}
      >
        <div className="text-center">
          <h2 id="delete-senior-title" className="text-xl font-bold text-[#3A1A5C]">
            Usunąć profil podopiecznego?
          </h2>
          <p className="text-sm text-gray-500 mt-1 wrap-break-word">„{fullName}”</p>
        </div>

        <div className="rounded-xl border border-rose-200 px-4 py-3 text-sm text-gray-600">
          <p className="font-semibold text-rose-600">Tej operacji nie można cofnąć.</p>
          <p className="mt-1">Profil zostanie trwale usunięty razem ze wszystkimi powiązanymi danymi:</p>
          <ul className="mt-1 list-disc pl-5">
            {DELETED_DATA.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        </div>

        <label className="flex flex-col gap-1.5">
          <span className="text-sm text-gray-700">
            Wpisz <span className="font-semibold wrap-break-word">{fullName}</span>, aby potwierdzić.
          </span>
          <TextInput
            autoFocus
            autoComplete="off"
            value={confirmation}
            onChange={(event) => setConfirmation(event.target.value)}
            placeholder={fullName}
            className="focus:!border-gray-400 focus:!ring-gray-200"
          />
        </label>

        <div className="flex justify-end gap-3 pt-5 border-t border-gray-100">
          <SecondaryButton variant="gray" onClick={onClose}>Anuluj</SecondaryButton>
          <DangerButton type="submit" disabled={!isConfirmed}>
            Usuń profil
          </DangerButton>
        </div>
      </form>
    </Modal>
  );
};
