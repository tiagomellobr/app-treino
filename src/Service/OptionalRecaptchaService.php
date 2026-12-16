<?php

namespace App\Service;

use TdmSistemasWeb\CoreBundle\Service\RecaptchaService;
use Symfony\Component\DependencyInjection\Attribute\AsDecorator;
use Symfony\Component\DependencyInjection\Attribute\Autowire;
use Symfony\Contracts\HttpClient\HttpClientInterface;

/**
 * Disables reCAPTCHA in the dev environment or when RECAPTCHA_SECRET_KEY is blank.
 * The core bundle's service rejects every request with a blank key.
 */
#[AsDecorator(RecaptchaService::class)]
class OptionalRecaptchaService extends RecaptchaService
{
    public function __construct(
        HttpClientInterface $httpClient,
        #[Autowire(env: 'RECAPTCHA_SECRET_KEY')]
        private readonly string $secret,
        #[Autowire('%kernel.environment%')]
        private readonly string $environment,
    ) {
        parent::__construct($httpClient, $secret);
    }

    public function isValid(string $token, string $action): bool
    {
        return 'dev' === $this->environment || '' === $this->secret || parent::isValid($token, $action);
    }
}
