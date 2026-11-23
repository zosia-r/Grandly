import { useState } from 'react';
import { Bell } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { MenuAction } from '../../components/menu';
import { SwitchTrack } from '../../components/ui';
import { useAlerts } from '../alerts/alerts-context';

// Push notifications on this device; denied / unsupported / failed are shown in the label
export const NotificationsMenuSection = () => {
  const { t } = useTranslation('account');
  const { pushStatus, enablePush, disablePush } = useAlerts();
  const [busy, setBusy] = useState(false);
  const enabled = pushStatus === 'enabled';

  const toggle = async () => {
    if (busy) return;
    setBusy(true);
    await (enabled ? disablePush() : enablePush());
    setBusy(false);
  };

  return (
    <MenuAction
      role="menuitemcheckbox"
      checked={enabled}
      icon={<Bell size={15} strokeWidth={1.75} />}
      label={t(`menu.notifications.${pushStatus}`)}
      trailing={<SwitchTrack checked={enabled} className={busy ? 'opacity-60' : ''} />}
      onClick={() => void toggle()}
      className="border-t border-gray-100"
    />
  );
};
