<?php

namespace App\Entity;

use App\Repository\TrainingRepository;
use Doctrine\DBAL\Types\Types;
use Doctrine\ORM\Mapping as ORM;
use Symfony\Component\Validator\Constraints as Assert;
use TdmSistemasWeb\CoreBundle\Entity\User;

#[ORM\Entity(repositoryClass: TrainingRepository::class)]
#[ORM\HasLifecycleCallbacks]
class Training
{
    #[ORM\Id]
    #[ORM\GeneratedValue]
    #[ORM\Column]
    private ?int $id = null;

    #[ORM\ManyToOne]
    #[ORM\JoinColumn(nullable: false)]
    private ?User $user = null;

    #[ORM\ManyToOne]
    #[ORM\JoinColumn(nullable: false)]
    private ?TrainingType $trainingType = null;

    #[ORM\Column(type: Types::DATE_IMMUTABLE)]
    #[Assert\NotNull]
    private ?\DateTimeImmutable $date = null;

    #[ORM\Column]
    #[Assert\Positive]
    private int $durationMinutes = 0;

    #[ORM\Column]
    #[Assert\PositiveOrZero]
    private int $distanceMeters = 0;

    /**
     * TSS = (durationMinutes × IF²) / 60 × 100.
     * Recalculated on every persist/update via calculateTss().
     */
    #[ORM\Column(type: Types::DECIMAL, precision: 8, scale: 2)]
    private string $tss = '0.00';

    #[ORM\Column(type: Types::TEXT, nullable: true)]
    private ?string $notes = null;

    /** Planned sessions only feed the projected PMC lines until marked as done. */
    #[ORM\Column(options: ['default' => false])]
    private bool $planned = false;

    #[ORM\Column]
    private \DateTimeImmutable $createdAt;

    #[ORM\Column]
    private \DateTimeImmutable $updatedAt;

    #[ORM\PrePersist]
    public function onPrePersist(): void
    {
        $this->createdAt = new \DateTimeImmutable();
        $this->updatedAt = new \DateTimeImmutable();
        $this->calculateTss();
    }

    #[ORM\PreUpdate]
    public function onPreUpdate(): void
    {
        $this->updatedAt = new \DateTimeImmutable();
        $this->calculateTss();
    }

    public function calculateTss(): void
    {
        if ($this->trainingType === null || $this->durationMinutes <= 0) {
            $this->tss = '0.00';
            return;
        }

        $if = (float) $this->trainingType->getIntensityFactor();
        $this->tss = (string) round(($this->durationMinutes * $if * $if) / 60 * 100, 2);
    }

    public function getId(): ?int { return $this->id; }

    public function getUser(): ?User { return $this->user; }
    public function setUser(?User $user): static { $this->user = $user; return $this; }

    public function getTrainingType(): ?TrainingType { return $this->trainingType; }
    public function setTrainingType(?TrainingType $trainingType): static { $this->trainingType = $trainingType; return $this; }

    public function getDate(): ?\DateTimeImmutable { return $this->date; }
    public function setDate(?\DateTimeImmutable $date): static { $this->date = $date; return $this; }

    public function getDurationMinutes(): int { return $this->durationMinutes; }
    public function setDurationMinutes(int $durationMinutes): static { $this->durationMinutes = $durationMinutes; return $this; }

    public function getDistanceMeters(): int { return $this->distanceMeters; }
    public function setDistanceMeters(int $distanceMeters): static { $this->distanceMeters = $distanceMeters; return $this; }

    public function getTss(): string { return $this->tss; }

    public function getNotes(): ?string { return $this->notes; }
    public function setNotes(?string $notes): static { $this->notes = $notes; return $this; }

    public function isPlanned(): bool { return $this->planned; }
    public function setPlanned(bool $planned): static { $this->planned = $planned; return $this; }

    public function getCreatedAt(): \DateTimeImmutable { return $this->createdAt; }
    public function getUpdatedAt(): \DateTimeImmutable { return $this->updatedAt; }
}
