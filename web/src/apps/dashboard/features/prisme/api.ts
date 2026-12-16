import type { Api } from '@jellyfin/sdk';
import { useMutation, useQuery } from '@tanstack/react-query';

import { useApi } from 'hooks/useApi';
import { queryClient } from 'utils/query/queryClient';

/** État des services renvoyé par le plugin : jamais les clés elles-mêmes. */
export interface PrismeServicesStatus {
    Tmdb: { Configured: boolean }
    Omdb: { Configured: boolean }
    Gemini: { Configured: boolean }
    GeminiModel: string
    RecommendationsEnabled: boolean
    CachedRecommendations: number
}

/** Champs absents : inchangés. Chaîne vide : clé retirée. */
export interface PrismeServicesUpdate {
    TmdbApiKey?: string
    OmdbApiKey?: string
    GeminiApiKey?: string
    GeminiModel?: string
    RecommendationsEnabled?: boolean
}

export type PrismeService = 'tmdb' | 'omdb' | 'gemini';

export interface PrismeTestResult {
    Ok: boolean
    Message: string
}

export const PRISME_SERVICES_KEY = 'PrismeServices';

const request = async <T>(api: Api, method: string, path: string, data?: unknown): Promise<T> => {
    const response = await api.axiosInstance.request<T>({
        url: `${api.basePath}/Prisme/Admin/${path}`,
        method,
        data,
        headers: { Authorization: api.authorizationHeader }
    });
    return response.data;
};

export const usePrismeServices = () => {
    const { api } = useApi();
    return useQuery({
        queryKey: [ PRISME_SERVICES_KEY ],
        queryFn: () => request<PrismeServicesStatus>(api!, 'GET', 'Services'),
        enabled: !!api,
        retry: false
    });
};

export const useUpdatePrismeServices = () => {
    const { api } = useApi();
    return useMutation({
        mutationFn: (update: PrismeServicesUpdate) => request<PrismeServicesStatus>(api!, 'POST', 'Services', update),
        onSuccess: status => queryClient.setQueryData([ PRISME_SERVICES_KEY ], status)
    });
};

export const useTestPrismeService = () => {
    const { api } = useApi();
    return useMutation({
        mutationFn: ({ service, apiKey, model }: { service: PrismeService, apiKey?: string, model?: string }) =>
            request<PrismeTestResult>(api!, 'POST', `Services/${service}/Test`, { ApiKey: apiKey, Model: model })
    });
};

export const useClearPrismeRecommendations = () => {
    const { api } = useApi();
    return useMutation({
        mutationFn: () => request<void>(api!, 'DELETE', 'Recommendations/Cache'),
        onSuccess: () => queryClient.invalidateQueries({ queryKey: [ PRISME_SERVICES_KEY ] })
    });
};
