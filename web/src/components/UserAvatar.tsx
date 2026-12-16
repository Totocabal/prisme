import React, { type FC } from 'react';
import type { UserDto } from '@jellyfin/sdk/lib/generated-client/models/user-dto';
import Avatar, { type AvatarProps } from '@mui/material/Avatar';
import type {} from '@mui/material/themeCssVarsAugmentation';

import profileIcon from 'assets/prisme/icons/profile.svg';
import { useApi } from 'hooks/useApi';

interface UserAvatarProps extends AvatarProps {
    user?: UserDto,
    size?: number
}

const UserAvatar: FC<UserAvatarProps> = ({
    user,
    size
}) => {
    const { api } = useApi();

    return user ? (
        <Avatar
            alt={user.Name ?? undefined}
            src={
                api && user.Id && user.PrimaryImageTag ?
                    `${api.basePath}/Users/${user.Id}/Images/Primary?tag=${user.PrimaryImageTag}` :
                    undefined
            }
            // eslint-disable-next-line react/jsx-no-bind
            sx={(theme) => ({
                bgcolor: theme.vars.palette.background.paper,
                color: 'inherit',
                width: size,
                height: size,
                '& > .prismeAvatarPlaceholder': {
                    width: '60%',
                    height: '60%'
                }
            })}
        >
            <img className='prismeAvatarPlaceholder' src={profileIcon} alt='' draggable={false} />
        </Avatar>
    ) : null;
};

export default UserAvatar;
