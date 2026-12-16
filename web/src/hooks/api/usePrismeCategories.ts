import type { Api } from '@jellyfin/sdk';
import { useMutation, useQuery } from '@tanstack/react-query';

import type { PrismeCategory, PrismeCategoryList } from 'lib/prisme/categories';
import { queryClient } from 'utils/query/queryClient';

import { useApi } from '../useApi';

export const PRISME_CATEGORIES_KEY = 'PrismeCategories';

const request = async (api: Api, method: string, data?: unknown) => (await api.axiosInstance.request<PrismeCategoryList>({
    url: `${api.basePath}/Prisme/Categories`,
    method,
    data,
    headers: { Authorization: api.authorizationHeader }
})).data;

/** Catégories du plugin ; erreur (sans nouvel essai) quand le serveur n'a pas le plugin. */
export const usePrismeCategories = () => {
    const { api } = useApi();
    return useQuery({
        queryKey: [ PRISME_CATEGORIES_KEY ],
        queryFn: () => request(api!, 'GET'),
        enabled: !!api,
        retry: false
    });
};

export const useSavePrismeCategories = () => {
    const { api } = useApi();
    return useMutation({
        mutationFn: (categories: PrismeCategory[]) => request(api!, 'POST', categories),
        onSuccess: list => queryClient.setQueryData([ PRISME_CATEGORIES_KEY ], list)
    });
};

export const useResetPrismeCategories = () => {
    const { api } = useApi();
    return useMutation({
        mutationFn: () => request(api!, 'DELETE'),
        onSuccess: list => queryClient.setQueryData([ PRISME_CATEGORIES_KEY ], list)
    });
};
