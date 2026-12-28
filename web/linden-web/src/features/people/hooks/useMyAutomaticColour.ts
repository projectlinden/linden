import { useQuery } from '@tanstack/react-query';
import { useMe } from '../../account/hooks/useMe';
import { automaticColourFor } from '../person-colour';

/** My automatic colour (UX-014) – worked out on this phone from my user id; undefined until the id has arrived. */
export function useMyAutomaticColour() {
  const me = useMe();
  const userId = me.data?.userId;
  const colour = useQuery({
    queryKey: ['my-automatic-colour', userId],
    queryFn: () => automaticColourFor(userId ?? ''),
    enabled: userId !== undefined,
    staleTime: Infinity,
  });
  return { colour: colour.data, error: me.error ?? colour.error };
}
