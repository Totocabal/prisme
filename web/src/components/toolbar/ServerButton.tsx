import Button from '@mui/material/Button/Button';
import React, { FC } from 'react';
import { Link } from 'react-router-dom';

import icon from 'assets/prisme/logo.svg';
import { useSystemInfo } from 'hooks/useSystemInfo';

const ServerButton: FC = () => {
    const { data: systemInfo } = useSystemInfo();

    return (
        <Button
            variant='text'
            size='large'
            color='inherit'
            title={systemInfo?.ServerName || undefined}
            startIcon={
                <img
                    src={icon}
                    alt=''
                    aria-hidden
                    style={{
                        height: '1.5rem',
                        width: '1.5rem'
                    }}
                />
            }
            component={Link}
            to='/'
        >
            Prisme
        </Button>
    );
};

export default ServerButton;
