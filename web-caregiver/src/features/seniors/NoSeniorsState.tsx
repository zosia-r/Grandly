import { UserPlus, Users } from 'lucide-react';
import { Card, EmptyState, PageContainer, PrimaryButton } from '../../components/ui';

export const NoSeniorsState = ({ onAddSenior }: { onAddSenior: () => void }) => {
  return (
    <PageContainer>
      <Card className="flex flex-col items-center">
        <EmptyState
          icon={<Users size={40} />}
          text="Nie masz jeszcze przypisanych podopiecznych. Dodaj profil podopiecznego."
        />
        <PrimaryButton icon={<UserPlus size={16} />} onClick={onAddSenior}>
          Dodaj podopiecznego
        </PrimaryButton>
      </Card>
    </PageContainer>
  );
};
