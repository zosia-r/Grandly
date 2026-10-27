import { UserPlus, Users } from 'lucide-react';
import { Card, EmptyState, PageContainer, PrimaryButton } from '../../components/ui';
import { useAddSeniorFlow } from './useAddSeniorFlow';

// Shown instead of every page while the caregiver has no seniors
export const NoSeniorsState = () => {
  const { openAddSenior, modals } = useAddSeniorFlow();

  return (
    <PageContainer>
      <Card className="flex flex-col items-center">
        <EmptyState
          icon={<Users size={40} />}
          text="Nie masz jeszcze przypisanych podopiecznych. Dodaj profil podopiecznego."
        />
        <PrimaryButton icon={<UserPlus size={16} />} onClick={openAddSenior}>
          Dodaj podopiecznego
        </PrimaryButton>
      </Card>
      {modals}
    </PageContainer>
  );
};
