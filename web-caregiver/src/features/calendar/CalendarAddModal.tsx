import { useState } from 'react';
import { Activity, AlignLeft, CalendarDays, Clock, FileText, Footprints, Gift, MoreHorizontal, Pill as PillIcon, Stethoscope, Tag } from 'lucide-react';
import {
  Modal,
  FormField,
  TextInput,
  TextArea,
  TimePicker,
  SegmentedControl,
  OptionCardGroup,
  PrimaryButton,
  SecondaryButton,
} from '../../components/ui';
import { DatePicker } from './DatePicker';
import { useCalendar } from './calendar-context';
import {
  EVENT_TYPE_LABEL,
  REMINDER_TYPE_LABEL,
  type EntryKind,
  type EventType,
  type PlanItemType,
} from './calendar-data';

type ReminderType = Exclude<PlanItemType, 'EVENT'>;

const kindOptions: { value: EntryKind; label: string }[] = [
  { value: 'EVENT', label: 'Wydarzenie' },
  { value: 'REMINDER', label: 'Przypomnienie' },
];

const eventTypeOptions: { value: EventType; label: string; icon: React.ReactNode }[] = [
  { value: 'DOCTOR', label: EVENT_TYPE_LABEL.DOCTOR, icon: <Stethoscope size={24} /> },
  { value: 'BIRTHDAY', label: EVENT_TYPE_LABEL.BIRTHDAY, icon: <Gift size={24} /> },
  { value: 'OTHER', label: EVENT_TYPE_LABEL.OTHER, icon: <MoreHorizontal size={24} /> },
];

const reminderTypeOptions: { value: ReminderType; label: string; icon: React.ReactNode }[] = [
  { value: 'MEASUREMENT', label: REMINDER_TYPE_LABEL.MEASUREMENT, icon: <Activity size={24} /> },
  { value: 'MEDICATION', label: REMINDER_TYPE_LABEL.MEDICATION, icon: <PillIcon size={24} /> },
  { value: 'MEDICAL_VISIT', label: REMINDER_TYPE_LABEL.MEDICAL_VISIT, icon: <Stethoscope size={24} /> },
  { value: 'ACTIVITY', label: REMINDER_TYPE_LABEL.ACTIVITY, icon: <Footprints size={24} /> },
];

export const CalendarAddModal = ({ initialDate, onClose }: { initialDate: string; onClose: () => void }) => {
  const { addEntry } = useCalendar();
  const [kind, setKind] = useState<EntryKind>('EVENT');
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [date, setDate] = useState(initialDate);
  const [time, setTime] = useState('');
  const [eventType, setEventType] = useState<EventType>('DOCTOR');
  const [reminderType, setReminderType] = useState<ReminderType>('MEASUREMENT');

  const [submitted, setSubmitted] = useState(false);

  const titleError = submitted && title.trim() === '' ? 'Podaj tytuł' : undefined;
  const dateError = submitted && date === '' ? 'Wybierz datę' : undefined;
  const timeError = submitted && time === '' ? 'Wybierz godzinę' : undefined;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitted(true);
    if (title.trim() === '' || date === '' || time === '') return;
    addEntry({ kind, title: title.trim(), description: description.trim(), date, time, eventType, reminderType });
    onClose();
  };

  return (
    <Modal onClose={onClose} maxWidth="max-w-2xl" cardClassName="p-8">
      <form onSubmit={handleSubmit} className="flex flex-col gap-5">
        <div className="text-center">
          <h2 className="text-2xl font-bold text-[#3A1A5C]">Dodaj do kalendarza</h2>
          <p className="text-sm text-gray-400 mt-1">Utwórz wydarzenie lub przypomnienie</p>
        </div>

        <div className="mx-auto w-full max-w-sm">
          <SegmentedControl value={kind} onChange={setKind} options={kindOptions} />
        </div>

        <FormField label="Tytuł" icon={<FileText size={18} />} error={titleError}>
          <TextInput invalid={!!titleError} value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Wpisz tytuł" />
        </FormField>

        <FormField label="Opis" icon={<AlignLeft size={18} />}>
          <TextArea
            rows={3}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            placeholder="Dodaj opis"
          />
        </FormField>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-5">
          <FormField label="Data" icon={<CalendarDays size={18} />} error={dateError}>
            <DatePicker invalid={!!dateError} value={date} onChange={setDate} />
          </FormField>
          <FormField label="Godzina" icon={<Clock size={18} />} error={timeError}>
            <TimePicker invalid={!!timeError} value={time} onChange={setTime} />
          </FormField>
        </div>

        <FormField label={kind === 'EVENT' ? 'Typ wydarzenia' : 'Typ przypomnienia'} icon={<Tag size={18} />}>
          {kind === 'EVENT' ? (
            <OptionCardGroup
              value={eventType}
              onChange={setEventType}
              options={eventTypeOptions}
              className="grid-cols-3"
            />
          ) : (
            <OptionCardGroup
              value={reminderType}
              onChange={setReminderType}
              options={reminderTypeOptions}
              className="grid-cols-2 sm:grid-cols-4"
            />
          )}
        </FormField>

        <div className="flex justify-end gap-3 mt-4 pt-6 border-t border-gray-100">
          <SecondaryButton onClick={onClose}>Anuluj</SecondaryButton>
          <PrimaryButton type="submit">Zapisz</PrimaryButton>
        </div>
      </form>
    </Modal>
  );
};
