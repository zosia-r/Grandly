import { UserPlus, Users } from 'lucide-react';
import { Card, EmptyState, PageContainer, PrimaryButton } from '../../components/ui';
import { useTranslation } from 'react-i18next';

export const NoSeniorsState = ({ onAddSenior }: { onAddSenior: () => void }) => {
  const { t } = useTranslation('seniors');
  return (
    <PageContainer>
      <Card className="flex flex-col items-center">
        <EmptyState
          icon={<Users size={40} />}
          text={t('empty')}
        />
        <PrimaryButton icon={<UserPlus size={16} />} onClick={onAddSenior}>
          {t('addSenior')}
        </PrimaryButton>
      </Card>
    </PageContainer>
  );
};
