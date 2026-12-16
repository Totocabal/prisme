import type { Api } from '@jellyfin/sdk';
import { useMutation, useQuery } from '@tanstack/react-query';

import { useApi } from 'hooks/useApi';
import { queryClient } from 'utils/query/queryClient';

/** Un film ou une série TMDb proposé par le plugin, avec sa note de correspondance (0 à 100). */
export interface IdentificationProposal {
    Kind: 'movie' | 'tv'
    TmdbId: number
    Name: string
    OriginalName?: string
    Year?: number
    RuntimeMinutes?: number
    EpisodeCount?: number
    Overview?: string
    PosterUrl?: string
    Score: number
    Reason: string
}

/** Titre dont l'identification est douteuse. */
export interface DoubtfulTitle {
    ItemId: string
    Kind: 'movie' | 'tv'
    Name: string
    FileName: string
    Year?: number
    RuntimeMinutes?: number
    EpisodeCount?: number
    CurrentTmdbId?: number
    Reason: string
    Proposals: IdentificationProposal[]
}

export interface IdentificationStatus {
    Available: boolean
    Enabled: boolean
    Items: DoubtfulTitle[]
}

export const IDENTIFY_TASK_KEY = 'PrismeIdentify';

export const IDENTIFICATION_QUERY_KEY = 'PrismeIdentification';

const request = async <T>(api: Api, method: string, path: string, data?: unknown, params?: Record<string, string>): Promise<T> => {
    const response = await api.axiosInstance.request<T>({
        url: `${api.basePath}/Prisme/Admin/Identification${path}`,
        method,
        data,
        params,
        headers: { Authorization: api.authorizationHeader }
    });
    return response.data;
};

/** Durée lisible : « 1 h 52 » ou « 22 min ». */
export const formatRuntime = (minutes?: number) => {
    if (!minutes) return undefined;
    return minutes >= 60 ? `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, '0')}` : `${minutes} min`;
};

/** Couleur de la note : sûre, possible, peu probable. */
export const scoreColor = (score: number): 'success' | 'warning' | 'default' => {
    if (score >= 75) return 'success';
    if (score >= 50) return 'warning';
    return 'default';
};

export const useIdentification = () => {
    const { api } = useApi();
    return useQuery({
        queryKey: [ IDENTIFICATION_QUERY_KEY ],
        queryFn: () => request<IdentificationStatus>(api!, 'GET', ''),
        enabled: !!api,
        staleTime: 0
    });
};

const invalidate = () => queryClient.invalidateQueries({ queryKey: [ IDENTIFICATION_QUERY_KEY ] });

export const useApplyIdentification = () => {
    const { api } = useApi();
    return useMutation({
        mutationFn: ({ itemId, tmdbId }: { itemId: string, tmdbId: number }) =>
            request<void>(api!, 'POST', `/${itemId}/Apply`, { TmdbId: tmdbId }),
        onSuccess: invalidate
    });
};

export const useDismissIdentification = () => {
    const { api } = useApi();
    return useMutation({
        mutationFn: (itemId: string) => request<void>(api!, 'POST', `/${itemId}/Dismiss`),
        onSuccess: invalidate
    });
};

/** Nouvelles propositions pour un titre, avec un autre nom tapé par l'administrateur. */
export const useSearchProposals = () => {
    const { api } = useApi();
    return useMutation({
        mutationFn: ({ itemId, query }: { itemId: string, query: string }) =>
            request<IdentificationProposal[]>(api!, 'GET', `/${itemId}/Proposals`, undefined, { query })
    });
};
