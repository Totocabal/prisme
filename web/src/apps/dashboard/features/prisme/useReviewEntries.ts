import { BaseItemKind } from '@jellyfin/sdk/lib/generated-client/models/base-item-kind';
import { ItemFields } from '@jellyfin/sdk/lib/generated-client/models/item-fields';
import { getLibraryApi } from '@jellyfin/sdk/lib/utils/api/library-api';
import { useQuery } from '@tanstack/react-query';
import { useMemo } from 'react';

import { useApi } from 'hooks/useApi';

import { findReviewEntries } from './review';

export const REVIEW_QUERY_KEY = 'PrismeReview';

/** Films, séries et sagas auxquels il manque une image ; partagé par « À corriger » et « État du serveur ». */
export const useReviewEntries = () => {
    const { api, user } = useApi();
    const query = useQuery({
        queryKey: [ REVIEW_QUERY_KEY, user?.Id ],
        queryFn: async ({ signal }) => (await getLibraryApi(api!).getItems({
            userId: user!.Id,
            includeItemTypes: [ BaseItemKind.Movie, BaseItemKind.Series, BaseItemKind.BoxSet ],
            recursive: true,
            fields: [ ItemFields.SortName ],
            enableUserData: false
        }, { signal })).data.Items ?? [],
        enabled: !!api && !!user?.Id,
        // On revient souvent ici après avoir corrigé une fiche : toujours relire, en gardant l'ancienne liste affichée.
        staleTime: 0
    });
    const entries = useMemo(() => findReviewEntries(query.data ?? []), [ query.data ]);
    return { ...query, entries };
};
