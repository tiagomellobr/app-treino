<?php

namespace App\Service;

use App\Entity\Event;
use App\Entity\Training;
use App\Entity\TrainingType;
use App\Repository\EventRepository;
use App\Repository\TrainingRepository;
use App\Repository\TrainingTypeRepository;
use TdmSistemasWeb\CoreBundle\Entity\User;

/**
 * Builds the JSON backup payload shared with the Android app
 * (Ajustes → Importar JSON) and with `app:export-json`.
 */
class DataExportService
{
    public const VERSION = 1;

    public function __construct(
        private readonly TrainingRepository $trainings,
        private readonly TrainingTypeRepository $trainingTypes,
        private readonly EventRepository $events,
    ) {
    }

    /** @return array<string, mixed> */
    public function export(User $user): array
    {
        return [
            'version'       => self::VERSION,
            'exportedAt'    => (new \DateTimeImmutable())->format('Y-m-d'),
            'trainingTypes' => array_map(
                static fn (TrainingType $t) => [
                    'id'              => $t->getId(),
                    'name'            => $t->getName(),
                    'description'     => $t->getDescription(),
                    'color'           => $t->getColor(),
                    'intensityFactor' => (float) $t->getIntensityFactor(),
                ],
                $this->trainingTypes->findByUser($user),
            ),
            'trainings'     => array_map(
                static fn (Training $t) => [
                    'id'              => $t->getId(),
                    'trainingTypeId'  => $t->getTrainingType()->getId(),
                    'date'            => $t->getDate()->format('Y-m-d'),
                    'durationMinutes' => $t->getDurationMinutes(),
                    'distanceMeters'  => $t->getDistanceMeters(),
                    'notes'           => $t->getNotes(),
                    'planned'         => $t->isPlanned(),
                ],
                $this->trainings->findAllByUser($user),
            ),
            'events'        => array_map(
                static fn (Event $e) => [
                    'id'          => $e->getId(),
                    'name'        => $e->getName(),
                    'date'        => $e->getDate()->format('Y-m-d'),
                    'description' => $e->getDescription(),
                    'color'       => $e->getColor(),
                ],
                $this->events->findByUser($user),
            ),
        ];
    }

    public function encode(array $data): string
    {
        return json_encode($data, JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    }

    public function filename(): string
    {
        return sprintf('treino-%s.json', (new \DateTimeImmutable())->format('Y-m-d'));
    }
}
